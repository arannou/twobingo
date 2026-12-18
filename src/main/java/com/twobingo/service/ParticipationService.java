package com.twobingo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;

import com.twobingo.exceptions.ConflictException;
import com.twobingo.exceptions.ErrorCode;
import com.twobingo.exceptions.ForbiddenException;
import com.twobingo.exceptions.NotFoundException;
import com.twobingo.exceptions.ValidationException;
import com.twobingo.model.Grid;
import com.twobingo.model.JoinMode;
import com.twobingo.model.Participation;
import com.twobingo.model.ParticipationStatus;
import com.twobingo.model.User;
import com.twobingo.repository.GridRepository;
import com.twobingo.repository.ParticipationRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ParticipationService {

    private static final Logger logger = LoggerFactory.getLogger(ParticipationService.class);

    /** Same as the length of the participation.pseudo column. */
    static final int MAX_PSEUDO_LENGTH = 100;

    /** Colors assigned in turn to the participants of a grid. */
    static final List<String> PARTICIPANT_COLORS = List.of(
            "#e57373", "#64b5f6", "#81c784", "#ffb74d", "#ba68c8", "#4db6ac", "#f06292", "#a1887f");

    @Autowired
    private GridRepository gridRepository;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private GridSyncService gridSyncService;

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
                || (participation.getUser() == null && participation.getGuestToken() == null)) {
            throw new IllegalArgumentException("Grid and User (or guest token) must not be null");
        }
        if (participation.getColor() == null) {
            participation.setColor(nextColor(participation.getGrid()));
        }
        Participation saved = participationRepository.save(participation);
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
                ? participationRepository.findFirstByGridAndGuestToken(grid, requester.guestToken())
                : participationRepository.findFirstByGridAndUseraccount(grid, requester.user());
    }

    /**
     * The requester can see the grid and listen to its real-time events: the creator, or an
     * approved participant. Pending and kicked participants cannot (TBBUG-008).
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
     * A grid as shown in the dashboard of the requester, with the status of their participation
     * ({@code participationStatus}). The cells are only sent to the users who can view the grid:
     * a pending or kicked player gets an empty cells list (TBBUG-008).
     */
    public Map<String, Object> toDashboardMap(Grid grid, Requester requester) {
        Map<String, Object> map = grid.toResponseMap();
        boolean canView = canViewGrid(grid, requester);
        ParticipationStatus status = canView
                ? ParticipationStatus.APPROVED
                : findParticipation(grid, requester).map(Participation::getStatus).orElse(null);
        map.put("participationStatus", status != null ? status.name() : null);
        if (!canView) {
            map.put("cells", List.of());
        }
        return map;
    }

    /** The requester can check / un-check cells: approved participants only. */
    public boolean isApprovedParticipant(Grid grid, Requester requester) {
        return findParticipation(grid, requester).map(Participation::isApproved).orElse(false);
    }

    /** Grids of an anonymous player, found by the guest token of their browser. */
    public List<Grid> getGridsByGuest(String guestToken) {
        return participationRepository.findByGuestToken(guestToken).stream()
                .map(Participation::getGrid)
                .filter(grid -> grid != null)
                .toList();
    }

    /**
     * Join a grid through its share URL. The participation status follows the
     * grid's current join mode: APPROVED in OPEN mode, PENDING in APPROVAL mode.
     * If the requester already has a participation on the grid, it is returned as is.
     * A kicked player can join again: the status follows the current join mode (TB-22).
     *
     * @param requester the registered user or the guest; null for an anonymous player who
     *                  joins for the first time: a new guest token is then created
     */
    public Participation joinGrid(String shareURL, Requester requester, String pseudo)
            throws ForbiddenException, ValidationException, ConflictException, NotFoundException {
        Grid grid = gridRepository.findByShareURL(shareURL)
                .orElseThrow(() -> new NotFoundException(ErrorCode.INVITATION_NOT_FOUND));
        if (Boolean.TRUE.equals(grid.getIsArchived())) {
            throw new ForbiddenException(ErrorCode.GRID_ARCHIVED);
        }

        Optional<Participation> existing = findParticipation(grid, requester);
        if (existing.isPresent()) {
            if (existing.get().getStatus() == ParticipationStatus.KICKED) {
                return rejoinAfterKick(existing.get());
            }
            return existing.get();
        }

        String finalPseudo = pseudo == null ? "" : pseudo.trim();
        if (finalPseudo.isEmpty() && requester != null && !requester.isGuest()) {
            finalPseudo = requester.user().getUsername();
        }
        if (finalPseudo.isBlank()) {
            throw new ValidationException(ErrorCode.PSEUDO_REQUIRED);
        }
        if (finalPseudo.length() > MAX_PSEUDO_LENGTH) {
            throw new ValidationException(ErrorCode.PSEUDO_TOO_LONG,
                    "Pseudo cannot be longer than " + MAX_PSEUDO_LENGTH + " characters");
        }
        if (participationRepository.existsByGridAndPseudoIgnoreCase(grid, finalPseudo)) {
            throw new ConflictException(ErrorCode.PSEUDO_USED);
        }

        ParticipationStatus status = statusForJoinMode(grid);
        Participation participation;
        if (requester != null && !requester.isGuest()) {
            participation = new Participation(grid, requester.user(), finalPseudo, status);
        } else {
            participation = new Participation(grid, finalPseudo, status);
            participation.setGuestToken(requester != null ? requester.guestToken() : UUID.randomUUID().toString());
        }
        return createParticipation(participation);
    }

    /**
     * A kicked player joins again (TB-22). The status follows the current join mode of the grid:
     * APPROVED in OPEN mode, PENDING in APPROVAL mode (the creator must approve the player again).
     * The participation keeps its pseudo and its color.
     */
    private Participation rejoinAfterKick(Participation participation) {
        Grid grid = participation.getGrid();
        participation.setStatus(statusForJoinMode(grid));
        Participation saved = participationRepository.save(participation);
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
        for (Participation participation : participationRepository.findByGuestToken(guestToken)) {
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
     * Kicked participants are never returned. Each participant has {@code creator: true|false}.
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
     * Kick (remove) an approved participant from the grid (TB-22). Creator only. The creator cannot kick
     * themselves. The participation is kept with the status KICKED: the player cannot see the grid nor check
     * cells any more. Their sockets get {@code grid:kicked} and leave the grid room, then the room gets
     * {@code grid:updated}. Like approve, this also works on an archived grid.
     */
    public Participation kick(@NonNull Long gridId, @NonNull Long participationId, User user)
            throws ForbiddenException, ConflictException, NotFoundException {
        Participation participation = getForCreator(gridId, participationId, user);
        if (participation.getUser() != null && participation.getGrid().isCreatedBy(participation.getUser())) {
            throw new ConflictException(ErrorCode.CREATOR_NOT_KICKABLE);
        }
        if (participation.getStatus() != ParticipationStatus.APPROVED) {
            // a pending request is rejected, not kicked; a kicked player cannot be kicked again
            throw new ConflictException(ErrorCode.PARTICIPATION_NOT_APPROVED);
        }
        participation.setStatus(ParticipationStatus.KICKED);
        Participation saved = participationRepository.save(participation);
        logger.info("Participation {} kicked from grid {} by user {}", saved.getId(), gridId, user.getId());
        Requester player = saved.isAnonymous()
                ? Requester.ofGuest(saved.getGuestToken())
                : Requester.ofUser(saved.getUser());
        gridSyncService.removePlayerFromGrid(gridId, player);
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
