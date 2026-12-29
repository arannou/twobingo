package com.twobingo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;

import com.twobingo.exceptions.ConflictException;
import com.twobingo.exceptions.ErrorCode;
import com.twobingo.exceptions.ForbiddenException;
import com.twobingo.exceptions.NotFoundException;
import com.twobingo.exceptions.TooManyRequestsException;
import com.twobingo.exceptions.ValidationException;
import com.twobingo.model.CellOrder;
import com.twobingo.model.CellShuffler;
import com.twobingo.model.Grid;
import com.twobingo.model.JoinMode;
import com.twobingo.model.Participation;
import com.twobingo.model.ParticipationStatus;
import com.twobingo.model.TokenHasher;
import com.twobingo.model.User;
import com.twobingo.repository.GridRepository;
import com.twobingo.repository.ParticipationRepository;
import com.twobingo.service.AttemptLimitService.Action;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ParticipationService {

    private static final Logger logger = LoggerFactory.getLogger(ParticipationService.class);

    /** Same as the length of the participation.pseudo column. */
    static final int MAX_PSEUDO_LENGTH = 100;

    /** Unique constraint on (grid_id, pseudo_key), see changeset 007 (TBBUG-013). */
    static final String PSEUDO_UNIQUE_CONSTRAINT = "uk_participation_grid_pseudo_key";

    /** Colors assigned in turn to the participants of a grid. */
    static final List<String> PARTICIPANT_COLORS = List.of(
            "#e57373", "#64b5f6", "#81c784", "#ffb74d", "#ba68c8", "#4db6ac", "#f06292", "#a1887f");

    @Autowired
    private GridRepository gridRepository;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private GridSyncService gridSyncService;

    @Autowired
    private AttemptLimitService attemptLimitService;

    public List<Grid> getGridsByUser(User user) {
        List<Participation> participations = participationRepository.findByUseraccount(user);
        return participations.stream()
                .map(Participation::getGrid)
                .filter(gridObj -> gridObj != null)
                .collect(Collectors.toList());
    }

    public Participation getParticipationByGridAndUser(User user, Grid grid) {
        List<Participation> participations = participationRepository.findByUseraccount(user);
        return participations.stream()
                .filter(p -> p.getGrid() != null && p.getGrid().getId().equals(grid.getId()))
                .findFirst()
                .orElse(null);
    }

    public Participation createParticipation(@NonNull Participation participation) {
        if (participation.getGrid() == null
                || (participation.getUser() == null && participation.getGuestTokenHash() == null)) {
            throw new IllegalArgumentException("Grid and User (or guest token) must not be null");
        }
        if (participation.getColor() == null) {
            participation.setColor(nextColor(participation.getGrid()));
        }
        Participation saved = participationRepository.save(participation);
        gridRepository.updateLastActivityAt(participation.getGrid().getId(), LocalDateTime.now());
        gridSyncService.notifyGridUpdated(participation.getGrid().getId());
        return saved;
    }

    /**
     * Find the participation of the requester in a grid (registered user or anonymous guest).
     */
    public Optional<Participation> findParticipation(Grid grid, Requester requester) {
        if (grid == null || requester == null) {
            return Optional.empty();
        }
        return requester.isGuest()
                ? participationRepository.findFirstByGridAndGuestTokenHash(grid, requester.guestTokenHash())
                : participationRepository.findFirstByGridAndUseraccount(grid, requester.user());
    }

    /**
     * The requester can see the grid and listen to its real-time events: the creator, or an
     * approved participant. Pending, kicked and banned participants cannot (TBBUG-008, TB-22).
     */
    public boolean canViewGrid(Grid grid, Requester requester) {
        if (requester == null || grid == null) {
            return false;
        }
        if (!requester.isGuest() && grid.isCreatedBy(requester.user())) {
            return true;
        }
        return isApprovedParticipant(grid, requester);
    }

    /**
     * A grid as seen by a player who can view it: the grid with the order of its cells for this player
     * ({@code displayOrder}, a list of cell positions, TB-20). It is null when the order is fixed.
     */
    public Map<String, Object> toPlayerMap(Grid grid, Requester requester) {
        Map<String, Object> map = grid.toResponseMap();
        List<Integer> displayOrder = null;
        if (grid.getCellOrder() == CellOrder.RANDOM) {
            displayOrder = findParticipation(grid, requester)
                    .map(participation -> CellShuffler.shuffledPositions(grid.getSize(), participation.getId()))
                    .orElse(null);
        }
        map.put("displayOrder", displayOrder);
        return map;
    }

    /**
     * A grid as shown in the dashboard of the requester, with the status of their participation
     * ({@code participationStatus}). The cells are only sent to the users who can view the grid:
     * a pending, kicked or banned player gets an empty cells list (TBBUG-008).
     */
    public Map<String, Object> toDashboardMap(Grid grid, Requester requester) {
        Map<String, Object> map = toPlayerMap(grid, requester);
        boolean canView = canViewGrid(grid, requester);
        ParticipationStatus status = canView
                ? ParticipationStatus.APPROVED
                : findParticipation(grid, requester).map(Participation::getStatus).orElse(null);
        map.put("participationStatus", status != null ? status.name() : null);
        if (!canView) {
            map.put("cells", List.of());
            map.put("displayOrder", null);
        }
        return map;
    }

    /** The requester can check / un-check cells: approved participants only. */
    public boolean isApprovedParticipant(Grid grid, Requester requester) {
        return findParticipation(grid, requester).map(Participation::isApproved).orElse(false);
    }

    /** Grids of an anonymous player, found by the guest token of their browser. */
    public List<Grid> getGridsByGuest(String guestTokenHash) {
        return participationRepository.findByGuestTokenHash(guestTokenHash).stream()
                .map(Participation::getGrid)
                .filter(grid -> grid != null)
                .toList();
    }

    /**
     * Join a grid through its share URL. The participation status follows the
     * grid's current join mode: APPROVED in OPEN mode, PENDING in APPROVAL mode.
     * If the requester already has a participation on the grid, it is returned as is.
     * A kicked player can join again: the status follows the current join mode (TB-22).
     * A banned player can never join again (403 E018-player-removed).
     *
     * The number of attempts to join the same grid is limited (TB-24). A player who already has an approved or
     * pending participation is not concerned: opening the link again is not a new attempt.
     *
     * @param requester the registered user or the guest; null for an anonymous player who
     *                  joins for the first time: a new guest token is then created
     * @param clientAddress IP address of the client, to limit the attempts of the players without a token
     */
    public Participation joinGrid(String shareURL, Requester requester, String pseudo, String clientAddress)
            throws ForbiddenException, ValidationException, ConflictException, NotFoundException,
            TooManyRequestsException {
        Grid grid = gridRepository.findByShareURL(shareURL)
                .orElseThrow(() -> new NotFoundException(ErrorCode.INVITATION_NOT_FOUND));
        if (Boolean.TRUE.equals(grid.getIsArchived())) {
            throw new ForbiddenException(ErrorCode.GRID_ARCHIVED);
        }

        Optional<Participation> existing = findParticipation(grid, requester);
        if (existing.isPresent()) {
            if (existing.get().getStatus() == ParticipationStatus.BANNED) {
                logger.info("Banned participation {} tried to join grid {} again", existing.get().getId(), grid.getId());
                throw new ForbiddenException(ErrorCode.PLAYER_REMOVED);
            }
            if (existing.get().getStatus() == ParticipationStatus.KICKED) {
                checkJoinLimit(grid, requester, clientAddress);
                return rejoinAfterKick(existing.get());
            }
            return existing.get();
        }

        checkJoinLimit(grid, requester, clientAddress);
        String finalPseudo = pseudo == null ? "" : pseudo.trim();
        if (finalPseudo.isEmpty() && requester != null && !requester.isGuest()) {
            finalPseudo = pseudoFromUsername(requester.user());
        }
        if (finalPseudo.isBlank()) {
            throw new ValidationException(ErrorCode.PSEUDO_REQUIRED);
        }
        if (finalPseudo.length() > MAX_PSEUDO_LENGTH) {
            throw new ValidationException(ErrorCode.PSEUDO_TOO_LONG,
                    "Pseudo cannot be longer than " + MAX_PSEUDO_LENGTH + " characters");
        }
        if (participationRepository.existsByGridAndPseudoKey(grid, Participation.toPseudoKey(finalPseudo))) {
            throw new ConflictException(ErrorCode.PSEUDO_USED);
        }

        ParticipationStatus status = statusForJoinMode(grid);
        Participation participation;
        if (requester != null && !requester.isGuest()) {
            participation = new Participation(grid, requester.user(), finalPseudo, status);
        } else {
            participation = new Participation(grid, finalPseudo, status);
            if (requester != null) {
                participation.setGuestTokenHash(requester.guestTokenHash());
            } else {
                participation.setGuestToken(UUID.randomUUID().toString());
            }
        }
        try {
            return createParticipation(participation);
        } catch (DataIntegrityViolationException e) {
            // another player took the same pseudo between the check above and the insert (TBBUG-013)
            if (isPseudoUniqueViolation(e)) {
                logger.info("A pseudo was taken at the same moment in grid {}", grid.getId());
                throw new ConflictException(ErrorCode.PSEUDO_USED);
            }
            throw e;
        }
    }

    /**
     * The pseudo of a user who did not choose one: the username, cut to the length of the pseudo column (TBBUG-027).
     */
    static String pseudoFromUsername(User user) {
        String username = user.getUsername();
        if (username == null || username.length() <= MAX_PSEUDO_LENGTH) {
            return username;
        }
        // an emoji is two chars: do not keep only the first one
        int end = Character.isHighSurrogate(username.charAt(MAX_PSEUDO_LENGTH - 1))
                ? MAX_PSEUDO_LENGTH - 1
                : MAX_PSEUDO_LENGTH;
        return username.substring(0, end);
    }

    /**
     * A player with an account or a guest token has their own counter: several players behind the same address (same
     * home, same office) do not block each other. Without a token, only the address is known.
     */
    private void checkJoinLimit(Grid grid, Requester requester, String clientAddress)
            throws TooManyRequestsException {
        String player;
        if (requester == null) {
            player = "address:" + clientAddress;
        } else if (requester.isGuest()) {
            player = "guest:" + requester.guestTokenHash();
        } else {
            player = "user:" + requester.user().getId();
        }
        if (!attemptLimitService.tryAttempt(Action.JOIN, String.valueOf(grid.getId()), player)) {
            logger.warn("Join blocked for grid {} from {}: too many attempts", grid.getId(), clientAddress);
            throw new TooManyRequestsException(ErrorCode.TOO_MANY_JOIN_ATTEMPTS);
        }
    }

    private static boolean isPseudoUniqueViolation(DataIntegrityViolationException e) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.toLowerCase(Locale.ROOT).contains(PSEUDO_UNIQUE_CONSTRAINT);
    }

    /**
     * A kicked player joins again (TB-22). The status follows the current join mode of the grid:
     * PENDING in APPROVAL mode (the creator must approve the player again). A player can only be kicked in
     * APPROVAL mode, but the creator can switch the grid to OPEN mode later: the player is then APPROVED at once.
     * The participation keeps its pseudo and its color.
     */
    private Participation rejoinAfterKick(Participation participation) {
        Grid grid = participation.getGrid();
        participation.setStatus(statusForJoinMode(grid));
        Participation saved = participationRepository.save(participation);
        gridRepository.updateLastActivityAt(grid.getId(), LocalDateTime.now());
        logger.info("Kicked participation {} joins grid {} again with status {}",
                saved.getId(), grid.getId(), saved.getStatus());
        gridSyncService.notifyGridUpdated(grid.getId());
        return saved;
    }

    private static ParticipationStatus statusForJoinMode(Grid grid) {
        return grid.getJoinMode() == JoinMode.APPROVAL
                ? ParticipationStatus.PENDING
                : ParticipationStatus.APPROVED;
    }

    /**
     * Link the anonymous participations of a guest to a registered account (TB-10).
     * Only the participations of this guest token that use the given pseudo are linked.
     * A grid where the user already participates is skipped.
     *
     * @return the number of linked participations
     */
    public int linkGuestParticipations(User user, String guestToken, String pseudo) {
        if (user == null || guestToken == null || guestToken.isBlank() || pseudo == null || pseudo.isBlank()) {
            return 0;
        }
        String wantedPseudo = pseudo.trim();
        int linked = 0;
        for (Participation participation : participationRepository
                .findByGuestTokenHash(TokenHasher.hash(guestToken))) {
            if (!participation.isAnonymous() || !wantedPseudo.equalsIgnoreCase(participation.getPseudo())) {
                continue;
            }
            Grid grid = participation.getGrid();
            if (participationRepository.findFirstByGridAndUseraccount(grid, user).isPresent()) {
                logger.warn("User {} already participates in grid {}: guest participation {} not linked",
                        user.getId(), grid.getId(), participation.getId());
                continue;
            }
            participation.setUser(user);
            participation.setGuestToken(null);
            participationRepository.save(participation);
            gridSyncService.notifyGridUpdated(grid.getId());
            linked++;
        }
        logger.info("Linked {} guest participations to user {}", linked, user.getId());
        return linked;
    }

    /**
     * List participants of a grid. Approved participants are visible to the creator
     * and to approved participants. Pending participants are only returned to the creator.
     * Kicked and banned participants are never returned. Each participant has {@code creator: true|false}.
     */
    public Map<String, Object> getParticipants(@NonNull Long gridId, Requester requester)
            throws ForbiddenException, NotFoundException {
        Grid grid = findGrid(gridId);
        boolean isCreator = requester != null && !requester.isGuest() && grid.isCreatedBy(requester.user());
        if (!isCreator) {
            Optional<Participation> own = findParticipation(grid, requester);
            if (own.isEmpty() || !own.get().isApproved()) {
                throw new ForbiddenException(ErrorCode.APPROVED_PARTICIPANT_ONLY);
            }
        }
        List<Participation> all = participationRepository.findByGrid(grid);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("approved", toResponse(grid, all, ParticipationStatus.APPROVED));
        result.put("pending", isCreator ? toResponse(grid, all, ParticipationStatus.PENDING) : List.of());
        return result;
    }

    /** Approve a pending participation. Creator only. */
    public Participation approve(@NonNull Long gridId, @NonNull Long participationId, User user)
            throws ForbiddenException, ConflictException, NotFoundException {
        Participation participation = getPendingForCreator(gridId, participationId, user);
        participation.setStatus(ParticipationStatus.APPROVED);
        Participation saved = participationRepository.save(participation);
        gridRepository.updateLastActivityAt(gridId, LocalDateTime.now());
        gridSyncService.notifyGridUpdated(gridId);
        return saved;
    }

    /**
     * Reject a pending participation. Creator only. The participation is deleted so
     * that the player can request to join again later.
     */
    public void reject(@NonNull Long gridId, @NonNull Long participationId, User user)
            throws ForbiddenException, ConflictException, NotFoundException {
        Participation participation = getPendingForCreator(gridId, participationId, user);
        participationRepository.delete(participation);
        gridSyncService.notifyGridUpdated(gridId);
    }

    /**
     * Kick (remove) an approved participant from the grid (TB-22). Creator only, and only when the grid is in
     * APPROVAL mode: in OPEN mode a kicked player could join again at once, so the creator must ban instead.
     * The creator cannot kick themselves. The participation is kept with the status KICKED: the player cannot
     * see the grid nor check cells any more, but can ask to join again (the creator must approve them).
     * Their sockets get {@code grid:kicked} and leave the grid room, then the room gets {@code grid:updated}.
     * Like approve, this also works on an archived grid.
     */
    public Participation kick(@NonNull Long gridId, @NonNull Long participationId, User user)
            throws ForbiddenException, ConflictException, NotFoundException {
        Participation participation = getForCreator(gridId, participationId, user);
        if (participation.getGrid().getJoinMode() != JoinMode.APPROVAL) {
            throw new ConflictException(ErrorCode.KICK_NEEDS_APPROVAL_MODE);
        }
        checkNotCreator(participation);
        if (participation.getStatus() != ParticipationStatus.APPROVED) {
            // a pending request is rejected, not kicked; a kicked or banned player cannot be kicked
            throw new ConflictException(ErrorCode.PARTICIPATION_NOT_APPROVED);
        }
        return removeFromGrid(participation, ParticipationStatus.KICKED, GridSyncService.EVENT_GRID_KICKED, user);
    }

    /**
     * Ban a participant from the grid forever (TB-22). Creator only, in OPEN and APPROVAL modes. Works on an
     * approved, pending or kicked participation. The creator cannot ban themselves. The participation is kept
     * with the status BANNED: the player loses access like a kicked player, and {@link #joinGrid} always refuses
     * them. Their sockets get {@code grid:banned} and leave the grid room, then the room gets {@code grid:updated}.
     * Like approve, this also works on an archived grid.
     */
    public Participation ban(@NonNull Long gridId, @NonNull Long participationId, User user)
            throws ForbiddenException, ConflictException, NotFoundException {
        Participation participation = getForCreator(gridId, participationId, user);
        checkNotCreator(participation);
        if (participation.getStatus() == ParticipationStatus.BANNED) {
            throw new ConflictException(ErrorCode.PARTICIPATION_ALREADY_BANNED);
        }
        return removeFromGrid(participation, ParticipationStatus.BANNED, GridSyncService.EVENT_GRID_BANNED, user);
    }

    private static void checkNotCreator(Participation participation) throws ConflictException {
        if (participation.getUser() != null && participation.getGrid().isCreatedBy(participation.getUser())) {
            throw new ConflictException(ErrorCode.CREATOR_NOT_KICKABLE);
        }
    }

    /**
     * Save the new status (KICKED or BANNED), remove the player's sockets from the grid room with the given
     * event, then tell the room. Not transactional on purpose: the socket event is sent at once.
     */
    private Participation removeFromGrid(Participation participation, ParticipationStatus status, String event,
            User creator) {
        Long gridId = participation.getGrid().getId();
        participation.setStatus(status);
        Participation saved = participationRepository.save(participation);
        logger.info("Participation {} of grid {} is now {} (by user {})", saved.getId(), gridId, status,
                creator.getId());
        Requester player = saved.isAnonymous()
                ? Requester.ofGuest(saved.getGuestTokenHash())
                : Requester.ofUser(saved.getUser());
        gridSyncService.removePlayerFromGrid(gridId, player, event);
        gridSyncService.notifyGridUpdated(gridId);
        return saved;
    }

    private Participation getPendingForCreator(Long gridId, Long participationId, User user)
            throws ForbiddenException, ConflictException, NotFoundException {
        Participation participation = getForCreator(gridId, participationId, user);
        if (participation.getStatus() != ParticipationStatus.PENDING) {
            throw new ConflictException(ErrorCode.PARTICIPATION_NOT_PENDING);
        }
        return participation;
    }

    /** A participation of the grid, for a moderation action of the creator. */
    private Participation getForCreator(Long gridId, Long participationId, User user)
            throws ForbiddenException, NotFoundException {
        Grid grid = findGrid(gridId);
        if (!grid.isCreatedBy(user)) {
            throw new ForbiddenException(ErrorCode.CREATOR_ONLY);
        }
        return participationRepository.findById(participationId)
                .filter(p -> p.getGrid() != null && grid.getId().equals(p.getGrid().getId()))
                .orElseThrow(() -> new NotFoundException(ErrorCode.PARTICIPATION_NOT_FOUND));
    }

    private Grid findGrid(Long gridId) throws NotFoundException {
        return gridRepository.findById(gridId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.GRID_NOT_FOUND));
    }

    /** Participants with the given status. {@code creator} is true for the participation of the grid creator. */
    private List<Map<String, Object>> toResponse(Grid grid, List<Participation> participations,
            ParticipationStatus status) {
        return participations.stream()
                .filter(p -> p.getStatus() == status)
                .map(p -> {
                    Map<String, Object> map = p.toResponseMap();
                    map.put("creator", p.getUser() != null && grid.isCreatedBy(p.getUser()));
                    return map;
                })
                .toList();
    }

    private String nextColor(Grid grid) {
        long count = grid.getId() != null ? participationRepository.countByGrid(grid) : 0;
        return PARTICIPANT_COLORS.get((int) (count % PARTICIPANT_COLORS.size()));
    }
}
