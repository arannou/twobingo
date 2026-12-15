package com.twobingo.controller;

import org.springframework.beans.factory.annotation.Autowired;
import com.twobingo.dto.CellDto;
import com.twobingo.dto.GridDto;
import com.twobingo.dto.RegisterRequest;
import com.twobingo.exceptions.AuthException;
import com.twobingo.exceptions.ConflictException;
import com.twobingo.exceptions.ForbiddenException;
import com.twobingo.exceptions.ValidationException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.twobingo.model.Grid;
import com.twobingo.model.Cell;
import com.twobingo.model.User;
import com.twobingo.model.JoinMode;
import com.twobingo.model.Participation;
import com.twobingo.model.ParticipationStatus;
import com.twobingo.service.AccessService;
import com.twobingo.service.GridService;
import com.twobingo.service.Requester;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.twobingo.service.ParticipationService;
import com.twobingo.service.UserService;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import java.util.ArrayList;

@RestController
@RequestMapping("/api/twobingo")
@CrossOrigin(origins = "*")
public class TwobingoController {

    @Autowired
    private GridService gridService;

    @Autowired
    private UserService userService;

    @Autowired
    private ParticipationService participationService;

    @Autowired
    private AccessService accessService;

    private static final Logger logger = LoggerFactory.getLogger(TwobingoController.class);

    // User management endpoints CRUD operations for users, fetching user details,
    // etc.

    // @GetMapping("/users")
    // public ResponseEntity<List<User>> getAllUsers() {
    // return ResponseEntity.ok(userService.getAllUsers());
    // }

    // @GetMapping("/users/{id}")
    // public ResponseEntity<User> getUserById(@PathVariable Long id) {
    // return userService.getUserById(id)
    // .map(ResponseEntity::ok)
    // .orElseGet(() -> ResponseEntity.notFound().build());
    // }

    // @GetMapping("/users/username/{username}")
    // public ResponseEntity<User> getUserByUsername(@PathVariable String username)
    // {
    // return userService.getUserByUsername(username)
    // .map(ResponseEntity::ok)
    // .orElseGet(() -> ResponseEntity.notFound().build());
    // }

    @PostMapping("/users/register")
    public ResponseEntity<?> createUser(@RequestBody RegisterRequest request) {
        try {
            User user = new User();
            user.setUsername(request.getUsername());
            user.setPassword(request.getPassword());
            if (user.getUsername() == null || user.getUsername().trim().isEmpty()) {
                Map<String, String> errorResponse = Map.of("error", "Username is required");
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(errorResponse);
            }
            if (user.getPassword() == null || user.getPassword().trim().isEmpty()) {
                Map<String, String> errorResponse = Map.of("error", "Password is required");
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(errorResponse);
            }
            User createdUser = userService.createUser(user);
            // TB-10: link the games this browser played anonymously with the same pseudo
            int linked = participationService.linkGuestParticipations(createdUser, request.getGuestToken(),
                    request.getPseudo());

            // Build a json response without the password field
            Map<String, Object> successResponse = Map.of(
                    "username", createdUser.getUsername(),
                    "avatarImagePath", createdUser.getAvatarImagePath(),
                    "connectionToken", createdUser.getConnectionToken(),
                    "linkedParticipations", linked);
            return new ResponseEntity<>(successResponse, HttpStatus.CREATED);
        } catch (RuntimeException ex) {
            logger.warn("Error creating user: {}", ex.getMessage());
            Map<String, String> errorResponse = Map.of("error", ex.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(errorResponse);
        }
    }

    // @PutMapping("/users/{id}")
    // public ResponseEntity<User> updateUser(@PathVariable Long id, @RequestBody
    // User userDetails) {
    // try {
    // return ResponseEntity.ok(userService.updateUser(id, userDetails));
    // } catch (RuntimeException ex) {
    // return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    // }
    // }

    // @DeleteMapping("/users/{id}")
    // public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
    // userService.deleteUser(id);
    // return ResponseEntity.noContent().build();
    // }

    // @GetMapping("/users/{userId}/created-grids")
    // public ResponseEntity<List<Grid>> getCreatedGrids(@PathVariable Long userId)
    // {
    // return userService.getUserById(userId)
    // .map(user -> ResponseEntity.ok(userService.getCreatedGrids(user)))
    // .orElseGet(() -> ResponseEntity.notFound().build());
    // }

    @GetMapping("/grids/user")
    public ResponseEntity<?> getParticipatingGrids(@RequestHeader("Authorization") String token,
            @RequestParam(name = "archived", defaultValue = "false") boolean archived) {
        try {
            Requester requester = accessService.resolveHeader(token);
            // anonymous players see the grids of their browser (TB-10)
            List<Grid> grid = requester.isGuest()
                    ? participationService.getGridsByGuest(requester.guestToken())
                    : userService.getParticipatingGrids(requester.user());
            // the main dashboard list excludes archived grids, the archived view only shows them
            Map<String, Object> grids_map = Map.of("grids", grid
                    .stream()
                    .filter(g -> Boolean.TRUE.equals(g.getIsArchived()) == archived)
                    .map(Grid::toResponseMap)
                    .toList());
            return ResponseEntity.ok(grids_map);
        } catch (AuthException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        }

    }

    // Grid management endpoints CRUD operations for grids and cells, participation
    // management, etc.

    // @GetMapping("/grids")
    // public ResponseEntity<List<Grid>> getAllGrids(@RequestHeader("Authorization")
    // String token) {
    // return ResponseEntity.ok(gridService.getAllGrids());
    // }

    @GetMapping("/grids/{id}")
    public ResponseEntity<?> getGridById(@RequestHeader("Authorization") String token, @PathVariable Long id) {
        try {
            Requester requester = accessService.resolveHeader(token);
            Optional<Grid> gridOpt = gridService.getGridById(id);
            if (gridOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }
            Grid grid = gridOpt.get();
            // anonymous players only see their own grids; registered users are not checked yet (TBBUG-007)
            if (requester.isGuest() && !participationService.canViewGrid(grid, requester)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
            return ResponseEntity.ok(grid.toResponseMap());
        } catch (AuthException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        }
    }

    @PostMapping("/grids")
    public ResponseEntity<?> createGrid(@RequestHeader("Authorization") String token, @RequestBody GridDto gridDto) {
        try {
            User user = getValidUserFromToken(token);

            // Convert GridDto to Grid
            Grid grid = new Grid();
            grid.setName(gridDto.getName());
            grid.setDescription(gridDto.getDescription());
            grid.setSize(gridDto.getSize());
            grid.setTheme(gridDto.getTheme());
            grid.setColor(gridDto.getColor());
            grid.setIsArchived(gridDto.getIsArchived());
            if (gridDto.getJoinMode() != null) {
                grid.setJoinMode(gridDto.getJoinMode());
            }
            grid.setCreator(user);

            // Convert CellDto to Cell
            List<Cell> cells = new ArrayList<>();
            if (gridDto.getCells() != null) {
                for (CellDto cellDto : gridDto.getCells()) {
                    Cell cell = new Cell();
                    cell.setContent(cellDto.getContent());
                    cell.setIsChecked(cellDto.getChecked());
                    cell.setPosition(cellDto.getPosition());
                    cells.add(cell);
                }
            }
            grid.setCells(cells);

            // Create and validate the grid, then create a participation for the creator
            Grid createdGrid = gridService.createGrid(grid);
            Participation participation = new Participation(createdGrid, user,
                    user.getUsername(), ParticipationStatus.APPROVED);
            participationService.createParticipation(participation);

            Map<String, Object> responseGrid = createdGrid.toResponseMap();

            return new ResponseEntity<>(responseGrid,
                    HttpStatus.CREATED);

        } catch (AuthException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        } catch (ValidationException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        }
    }

    @PutMapping("/grids/{id}")
    public ResponseEntity<?> updateGrid(@RequestHeader("Authorization") String token,
            @PathVariable Long id, @RequestBody Grid gridDetails) {
        try {
            User user = getValidUserFromToken(token);

            if (id == null || id <= 0) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
            }

            // ensure user is participating in the grid before allowing update
            Optional<Grid> gridOpt = gridService.getGridById(id);
            if (!gridOpt.isPresent()) {
                return ResponseEntity.notFound().build();
            }
            Grid grid = gridOpt.get();
            Participation participation = participationService.getParticipationByGridAndUser(user, grid);
            if (participation == null || !participation.isApproved()) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
            Grid updatedGrid = gridService.updateGrid(id, gridDetails);
            return ResponseEntity.ok(updatedGrid.toResponseMap());
        } catch (RuntimeException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        } catch (ValidationException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ex.getMessage());
        } catch (AuthException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
    }

    // Delete a grid (creator only, TBBUG-005)
    @DeleteMapping("/grids/{id}")
    public ResponseEntity<?> deleteGrid(@RequestHeader("Authorization") String token, @PathVariable Long id) {
        try {
            User user = getValidUserFromToken(token);
            gridService.deleteGrid(id, user);
            return ResponseEntity.noContent().build();
        } catch (AuthException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        } catch (ForbiddenException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        }
    }

    // Check / un-check a cell (approved participants only, TBBUG-003)
    @PutMapping("/cells/{cellId}")
    public ResponseEntity<?> updateCell(@RequestHeader("Authorization") String token,
            @PathVariable Long cellId, @RequestBody Map<String, Boolean> cellDetails) {
        if (cellId == null || cellId <= 0) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        try {
            Requester requester = accessService.resolveHeader(token);
            return ResponseEntity.ok(gridService.checkCell(cellId, cellDetails.get("checked"), requester)
                    .toResponseMap());
        } catch (AuthException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        } catch (ForbiddenException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        } catch (IllegalStateException e) {
            // archived grids are read-only
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        }
    }

    // Archive / unarchive a grid (creator only)
    @PutMapping("/grids/{id}/archive")
    public ResponseEntity<?> setGridArchived(@RequestHeader("Authorization") String token,
            @PathVariable Long id, @RequestBody Map<String, Boolean> body) {
        try {
            User user = getValidUserFromToken(token);
            boolean archived = Boolean.TRUE.equals(body.get("archived"));
            return ResponseEntity.ok(gridService.setArchived(id, user, archived).toResponseMap());
        } catch (AuthException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        } catch (ForbiddenException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        }
    }

    // Change the join mode of a grid (creator only)
    @PutMapping("/grids/{id}/join-mode")
    public ResponseEntity<?> setGridJoinMode(@RequestHeader("Authorization") String token,
            @PathVariable Long id, @RequestBody Map<String, String> body) {
        try {
            User user = getValidUserFromToken(token);
            JoinMode joinMode;
            try {
                joinMode = JoinMode.valueOf(String.valueOf(body.get("joinMode")));
            } catch (IllegalArgumentException e) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Invalid join mode");
            }
            return ResponseEntity.ok(gridService.setJoinMode(id, user, joinMode).toResponseMap());
        } catch (AuthException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        } catch (ForbiddenException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (ValidationException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        }
    }

    // Join a grid with its invitation link; status follows the grid join mode.
    // Without a token, the player joins anonymously with a pseudo and receives a guest token (TB-10).
    @PostMapping("/join/{shareURL}")
    public ResponseEntity<?> joinGrid(@RequestHeader(value = "Authorization", required = false) String token,
            @PathVariable String shareURL, @RequestBody(required = false) Map<String, String> body) {
        try {
            // an unknown token (a rejected guest, a deleted grid, a guest whose games were linked) is handled
            // like no token: the player joins anonymously and receives a new guest token (review P1-1)
            Requester requester = accessService.resolveToken(AccessService.stripBearer(token)).orElse(null);
            String pseudo = body != null ? body.get("pseudo") : null;
            Participation participation = participationService.joinGrid(shareURL, requester, pseudo);
            Map<String, Object> response = participation.toResponseMap();
            response.put("gridId", participation.getGrid().getId());
            if (participation.isAnonymous()) {
                // only sent to the anonymous player, never in the participants list
                response.put("guestToken", participation.getGuestToken());
            }
            return ResponseEntity.ok(response);
        } catch (ForbiddenException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (ConflictException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        } catch (ValidationException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        }
    }

    // List participants of a grid (pending ones only for the creator)
    @GetMapping("/grids/{gridId}/participations")
    public ResponseEntity<?> getParticipations(@RequestHeader("Authorization") String token,
            @PathVariable Long gridId) {
        try {
            Requester requester = accessService.resolveHeader(token);
            return ResponseEntity.ok(participationService.getParticipants(gridId, requester));
        } catch (AuthException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        } catch (ForbiddenException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        }
    }

    // Approve a pending participation (creator only)
    @PutMapping("/grids/{gridId}/participations/{participationId}/approve")
    public ResponseEntity<?> approveParticipation(@RequestHeader("Authorization") String token,
            @PathVariable Long gridId, @PathVariable Long participationId) {
        try {
            User user = getValidUserFromToken(token);
            return ResponseEntity.ok(participationService.approve(gridId, participationId, user).toResponseMap());
        } catch (AuthException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        } catch (ForbiddenException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (ValidationException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        }
    }

    // Reject a pending participation (creator only)
    @DeleteMapping("/grids/{gridId}/participations/{participationId}")
    public ResponseEntity<?> rejectParticipation(@RequestHeader("Authorization") String token,
            @PathVariable Long gridId, @PathVariable Long participationId) {
        try {
            User user = getValidUserFromToken(token);
            participationService.reject(gridId, participationId, user);
            return ResponseEntity.noContent().build();
        } catch (AuthException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        } catch (ForbiddenException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (ValidationException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        }
    }

    @GetMapping("/grids/{gridId}/users")
    public ResponseEntity<List<User>> getUsersByGrid(@PathVariable Long gridId) {
        return gridService.getGridById(gridId)
                .map(grid -> ResponseEntity.ok(participationService.getUsersByGrid(grid)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/users/login")
    public ResponseEntity<?> login(@RequestBody User loginRequest) {
        Optional<User> userOpt = userService.login(loginRequest.getUsername(), loginRequest.getPassword());
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            Map<String, Object> response = Map.of(
                    "username", user.getUsername(),
                    "avatarImagePath", user.getAvatarImagePath(),
                    "connectionToken", user.getConnectionToken());
            return ResponseEntity.ok(response);
        } else {
            Map<String, String> errorResponse = Map.of("error", "Invalid username or password");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(errorResponse);
        }
    }

    // logout endpoint to invalidate the token
    @PostMapping("/users/logout")
    public ResponseEntity<?> logout(@RequestHeader("Authorization") String token) {
        // the token is stored without the "Bearer " prefix sent by the client
        if (token.startsWith("Bearer ")) {
            token = token.substring(7);
        }
        userService.logout(token);
        Map<String, String> response = Map.of("message", "Logged out successfully");
        return ResponseEntity.ok(response);
    }

    // is token valid endpoint to check if the token is valid
    @PostMapping("/validate-token")
    public ResponseEntity<?> validateToken(@RequestHeader("Authorization") String token) {
        try {
            User user = getValidUserFromToken(token);
            Map<String, Object> response = Map.of(
                    "username", user.getUsername(),
                    "avatarImagePath", user.getAvatarImagePath());
            return ResponseEntity.ok(response);
        } catch (AuthException e) {
            Map<String, String> errorResponse = Map.of("error", e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(errorResponse);
        }
    }

    // registered users only: a guest token is refused
    private User getValidUserFromToken(String token) throws AuthException {
        Requester requester = accessService.resolveHeader(token);
        if (requester.isGuest()) {
            throw new AuthException("This action needs an account");
        }
        return requester.user();
    }

    /**
     * Health check endpoint
     */
    @GetMapping("/health")
    public ResponseEntity<?> health() {
        Map<String, String> response = Map.of("status", "UP", "message", "Twobingo Service is running");
        return ResponseEntity.ok(response);
    }
}
