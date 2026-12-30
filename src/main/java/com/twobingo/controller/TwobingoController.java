package com.twobingo.controller;

import org.springframework.beans.factory.annotation.Autowired;
import com.twobingo.dto.CellDto;
import com.twobingo.dto.GridDto;
import com.twobingo.dto.RegisterRequest;
import com.twobingo.exceptions.AuthException;
import com.twobingo.exceptions.ErrorCode;
import com.twobingo.exceptions.ForbiddenException;
import com.twobingo.exceptions.NotFoundException;
import com.twobingo.exceptions.TooManyRequestsException;
import com.twobingo.exceptions.TwobingoException;
import com.twobingo.exceptions.ValidationException;

import jakarta.servlet.http.HttpServletRequest;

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
import com.twobingo.service.ParticipationService;
import com.twobingo.service.UserService;

import java.util.List;
import java.util.Map;

import java.util.ArrayList;

@RestController
@RequestMapping("/api/twobingo")
public class TwobingoController {

    @Autowired
    private GridService gridService;

    @Autowired
    private UserService userService;

    @Autowired
    private ParticipationService participationService;

    @Autowired
    private AccessService accessService;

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
    public ResponseEntity<?> createUser(@RequestBody RegisterRequest request, HttpServletRequest httpRequest)
            throws ValidationException, TooManyRequestsException {
        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(request.getPassword());
        // the service checks that the username and the password are not empty, and links the games
        // this browser played anonymously with the same pseudo (TB-10), in one transaction
        UserService.Registration registration = userService.registerUser(user, request.getGuestToken(),
                request.getPseudo(), httpRequest.getRemoteAddr());
        User createdUser = registration.user();
        int linked = registration.linkedParticipations();

        // Build a json response without the password field
        Map<String, Object> successResponse = Map.of(
                "username", createdUser.getUsername(),
                "avatarImagePath", createdUser.getAvatarImagePath(),
                "connectionToken", createdUser.getConnectionToken(),
                "linkedParticipations", linked);
        return new ResponseEntity<>(successResponse, HttpStatus.CREATED);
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
            @RequestParam(name = "archived", defaultValue = "false") boolean archived) throws AuthException {
        Requester requester = accessService.resolveHeader(token);
        // anonymous players see the grids of their browser (TB-10)
        List<Grid> grid = requester.isGuest()
                ? participationService.getGridsByGuest(requester.guestTokenHash())
                : userService.getParticipatingGrids(requester.user());
        // the main dashboard list excludes archived grids, the archived view only shows them
        Map<String, Object> grids_map = Map.of("grids", grid
                .stream()
                .filter(g -> Boolean.TRUE.equals(g.getIsArchived()) == archived)
                // pending players see the grid with a status but without its cells (TBBUG-008)
                .map(g -> participationService.toDashboardMap(g, requester))
                .toList());
        return ResponseEntity.ok(grids_map);
    }

    // Grid management endpoints CRUD operations for grids and cells, participation
    // management, etc.

    // @GetMapping("/grids")
    // public ResponseEntity<List<Grid>> getAllGrids(@RequestHeader("Authorization")
    // String token) {
    // return ResponseEntity.ok(gridService.getAllGrids());
    // }

    @GetMapping("/grids/{id}")
    public ResponseEntity<?> getGridById(@RequestHeader("Authorization") String token, @PathVariable Long id)
            throws TwobingoException {
        Requester requester = accessService.resolveHeader(token);
        Grid grid = gridService.getGridById(id).orElseThrow(() -> new NotFoundException(ErrorCode.GRID_NOT_FOUND));
        // only the creator and the approved participants can see the grid (TBBUG-007, TBBUG-008)
        if (!participationService.canViewGrid(grid, requester)) {
            throw new ForbiddenException(ErrorCode.GRID_NOT_VISIBLE);
        }
        return ResponseEntity.ok(participationService.toPlayerMap(grid, requester));
    }

    @PostMapping("/grids")
    public ResponseEntity<?> createGrid(@RequestHeader("Authorization") String token, @RequestBody GridDto gridDto)
            throws TwobingoException {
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
        grid.setCellOrder(gridDto.getCellOrder());
        grid.setCreator(user);

        // Convert CellDto to Cell
        List<Cell> cells = new ArrayList<>();
        if (gridDto.getCells() != null) {
            for (CellDto cellDto : gridDto.getCells()) {
                if (cellDto == null) {
                    continue;
                }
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

    }

    @PutMapping("/grids/{id}")
    public ResponseEntity<?> updateGrid(@RequestHeader("Authorization") String token,
            @PathVariable Long id, @RequestBody Grid gridDetails) throws TwobingoException {
        User user = getValidUserFromToken(token);
        if (id == null || id <= 0) {
            throw new ValidationException(ErrorCode.INVALID_ID);
        }

        // only the creator can edit the grid (decision 2026-12-22 #2)
        Grid grid = gridService.getGridById(id).orElseThrow(() -> new NotFoundException(ErrorCode.GRID_NOT_FOUND));
        if (!grid.isCreatedBy(user)) {
            throw new ForbiddenException(ErrorCode.CREATOR_ONLY);
        }
        Grid updatedGrid = gridService.updateGrid(id, gridDetails);
        return ResponseEntity.ok(updatedGrid.toResponseMap());
    }

    // Delete a grid (creator only, TBBUG-005)
    @DeleteMapping("/grids/{id}")
    public ResponseEntity<?> deleteGrid(@RequestHeader("Authorization") String token, @PathVariable Long id)
            throws TwobingoException {
        User user = getValidUserFromToken(token);
        gridService.deleteGrid(id, user);
        return ResponseEntity.noContent().build();
    }

    // Check / un-check a cell (approved participants only, TBBUG-003)
    @PutMapping("/cells/{cellId}")
    public ResponseEntity<?> updateCell(@RequestHeader("Authorization") String token,
            @PathVariable Long cellId, @RequestBody Map<String, Boolean> cellDetails) throws TwobingoException {
        if (cellId == null || cellId <= 0) {
            throw new ValidationException(ErrorCode.INVALID_ID);
        }
        Requester requester = accessService.resolveHeader(token);
        return ResponseEntity.ok(gridService.checkCell(cellId, cellDetails.get("checked"), requester)
                .toResponseMap());
    }

    // Archive / unarchive a grid (creator only)
    @PutMapping("/grids/{id}/archive")
    public ResponseEntity<?> setGridArchived(@RequestHeader("Authorization") String token,
            @PathVariable Long id, @RequestBody Map<String, Boolean> body) throws TwobingoException {
        User user = getValidUserFromToken(token);
        boolean archived = Boolean.TRUE.equals(body.get("archived"));
        return ResponseEntity.ok(gridService.setArchived(id, user, archived).toResponseMap());
    }

    // Change the join mode of a grid (creator only)
    @PutMapping("/grids/{id}/join-mode")
    public ResponseEntity<?> setGridJoinMode(@RequestHeader("Authorization") String token,
            @PathVariable Long id, @RequestBody Map<String, String> body) throws TwobingoException {
        User user = getValidUserFromToken(token);
        JoinMode joinMode;
        try {
            joinMode = JoinMode.valueOf(String.valueOf(body.get("joinMode")));
        } catch (IllegalArgumentException e) {
            throw new ValidationException(ErrorCode.JOIN_MODE_INVALID);
        }
        return ResponseEntity.ok(gridService.setJoinMode(id, user, joinMode).toResponseMap());
    }

    // Join a grid with its invitation link; status follows the grid join mode.
    // Without a token, the player joins anonymously with a pseudo and receives a guest token (TB-10).
    @PostMapping("/join/{shareURL}")
    public ResponseEntity<?> joinGrid(@RequestHeader(value = "Authorization", required = false) String token,
            @PathVariable String shareURL, @RequestBody(required = false) Map<String, String> body,
            HttpServletRequest request)
            throws TwobingoException {
        // an unknown token (a rejected guest, a deleted grid, a guest whose games were linked) is handled
        // like no token: the player joins anonymously and receives a new guest token (review P1-1)
        String sentToken = AccessService.stripBearer(token);
        Requester requester = accessService.resolveToken(sentToken).orElse(null);
        String browserGuestToken = body != null ? body.get("guestToken") : null;
        if (requester == null && browserGuestToken != null) {
            // the account session is ended: the player keeps the guest token of their older games (TBBUG-028)
            requester = accessService.resolveToken(browserGuestToken).filter(Requester::isGuest).orElse(null);
            sentToken = browserGuestToken;
        }
        String pseudo = body != null ? body.get("pseudo") : null;
        Participation participation = participationService.joinGrid(shareURL, requester, pseudo,
                request.getRemoteAddr());
        Map<String, Object> response = participation.toResponseMap();
        response.put("gridId", participation.getGrid().getId());
        if (participation.isAnonymous()) {
            // only sent to the anonymous player, never in the participants list
            // a new guest receives a new token; a known guest keeps the one they sent (TB-24: only hashes are saved)
            String newToken = participation.getGuestToken();
            response.put("guestToken", newToken != null ? newToken : sentToken);
        }
        return ResponseEntity.ok(response);
    }

    // List participants of a grid (pending ones only for the creator)
    @GetMapping("/grids/{gridId}/participations")
    public ResponseEntity<?> getParticipations(@RequestHeader("Authorization") String token,
            @PathVariable Long gridId) throws TwobingoException {
        Requester requester = accessService.resolveHeader(token);
        return ResponseEntity.ok(participationService.getParticipants(gridId, requester));
    }

    // Approve a pending participation (creator only)
    @PutMapping("/grids/{gridId}/participations/{participationId}/approve")
    public ResponseEntity<?> approveParticipation(@RequestHeader("Authorization") String token,
            @PathVariable Long gridId, @PathVariable Long participationId) throws TwobingoException {
        User user = getValidUserFromToken(token);
        return ResponseEntity.ok(participationService.approve(gridId, participationId, user).toResponseMap());
    }

    // Kick an approved participant (creator only, APPROVAL mode only, TB-22): the player loses access to
    // the grid at once, and can ask to join again
    @PutMapping("/grids/{gridId}/participations/{participationId}/kick")
    public ResponseEntity<?> kickParticipation(@RequestHeader("Authorization") String token,
            @PathVariable Long gridId, @PathVariable Long participationId) throws TwobingoException {
        User user = getValidUserFromToken(token);
        return ResponseEntity.ok(participationService.kick(gridId, participationId, user).toResponseMap());
    }

    // Ban a participant (creator only, TB-22): the player loses access to the grid and can never join it again
    @PutMapping("/grids/{gridId}/participations/{participationId}/ban")
    public ResponseEntity<?> banParticipation(@RequestHeader("Authorization") String token,
            @PathVariable Long gridId, @PathVariable Long participationId) throws TwobingoException {
        User user = getValidUserFromToken(token);
        return ResponseEntity.ok(participationService.ban(gridId, participationId, user).toResponseMap());
    }

    // Reject a pending participation (creator only)
    @DeleteMapping("/grids/{gridId}/participations/{participationId}")
    public ResponseEntity<?> rejectParticipation(@RequestHeader("Authorization") String token,
            @PathVariable Long gridId, @PathVariable Long participationId) throws TwobingoException {
        User user = getValidUserFromToken(token);
        participationService.reject(gridId, participationId, user);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/users/login")
    public ResponseEntity<?> login(@RequestBody User loginRequest, HttpServletRequest request)
            throws AuthException, TooManyRequestsException {
        // behind a reverse proxy, see "Reverse proxy" in docs/technical/deployment.md
        String clientAddress = request.getRemoteAddr();
        User user = userService.login(loginRequest.getUsername(), loginRequest.getPassword(), clientAddress)
                .orElseThrow(() -> new AuthException(ErrorCode.INVALID_CREDENTIALS));
        Map<String, Object> response = Map.of(
                "username", user.getUsername(),
                "avatarImagePath", user.getAvatarImagePath(),
                "connectionToken", user.getConnectionToken(),
                "admin", user.isAdmin());
        return ResponseEntity.ok(response);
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
    public ResponseEntity<?> validateToken(@RequestHeader("Authorization") String token) throws AuthException {
        User user = getValidUserFromToken(token);
        Map<String, Object> response = Map.of(
                "username", user.getUsername(),
                "avatarImagePath", user.getAvatarImagePath(),
                "admin", user.isAdmin());
        return ResponseEntity.ok(response);
    }

    // registered users only: a guest token is refused
    private User getValidUserFromToken(String token) throws AuthException {
        Requester requester = accessService.resolveHeader(token);
        if (requester.isGuest()) {
            throw new AuthException(ErrorCode.ACCOUNT_REQUIRED);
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
