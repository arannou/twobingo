package com.twobingo.service;

import com.twobingo.dto.CleanupStatus;
import com.twobingo.model.CleanupRun;
import com.twobingo.model.Grid;
import com.twobingo.model.Participation;
import com.twobingo.model.User;
import com.twobingo.repository.CleanupRunRepository;
import com.twobingo.repository.GridRepository;
import com.twobingo.repository.ParticipationRepository;
import com.twobingo.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Deletes the old data (TB-16, decisions 2026-12-23): the archived grids after 12 months without activity, and the
 * accounts after 2 years without activity, with all the grids they created.
 */
@Service
public class CleanupService {

    static final int ARCHIVED_GRID_MONTHS = 12;
    static final int INACTIVE_ACCOUNT_YEARS = 2;

    private static final Logger logger = LoggerFactory.getLogger(CleanupService.class);

    private final GridRepository gridRepository;
    private final UserRepository userRepository;
    private final ParticipationRepository participationRepository;
    private final CleanupRunRepository cleanupRunRepository;
    private final GridSyncService gridSyncService;
    private final TransactionOperations transaction;
    private final Clock clock;
    private final boolean automaticEnabled;

    public CleanupService(GridRepository gridRepository, UserRepository userRepository,
            ParticipationRepository participationRepository, CleanupRunRepository cleanupRunRepository,
            GridSyncService gridSyncService, TransactionOperations transaction, Clock clock,
            @Value("${twobingo.cleanup.enabled}") boolean automaticEnabled) {
        this.gridRepository = gridRepository;
        this.userRepository = userRepository;
        this.participationRepository = participationRepository;
        this.cleanupRunRepository = cleanupRunRepository;
        this.gridSyncService = gridSyncService;
        this.transaction = transaction;
        this.clock = clock;
        this.automaticEnabled = automaticEnabled;
    }

    private LocalDateTime gridLimit() {
        return LocalDateTime.now(clock).minusMonths(ARCHIVED_GRID_MONTHS);
    }

    private LocalDateTime accountLimit() {
        return LocalDateTime.now(clock).minusYears(INACTIVE_ACCOUNT_YEARS);
    }

    @Transactional(readOnly = true)
    public CleanupStatus getStatus() {
        List<CleanupStatus.GridCandidate> grids = gridRepository.findArchivedInactiveSince(gridLimit()).stream()
                .map(grid -> new CleanupStatus.GridCandidate(grid.getId(), grid.getName(),
                        grid.getCreator() != null ? grid.getCreator().getUsername() : null, grid.getLastActivityAt()))
                .toList();
        List<CleanupStatus.AccountCandidate> accounts = userRepository.findInactiveSince(accountLimit()).stream()
                .map(user -> new CleanupStatus.AccountCandidate(user.getId(), user.getUsername(), lastActivity(user),
                        gridRepository.countByCreator(user)))
                .toList();
        CleanupStatus.Run lastRun = cleanupRunRepository.findFirstByOrderByRunAtDescIdDesc()
                .map(CleanupStatus.Run::of).orElse(null);
        return new CleanupStatus(automaticEnabled, ARCHIVED_GRID_MONTHS, INACTIVE_ACCOUNT_YEARS, grids, accounts,
                lastRun);
    }

    private static LocalDateTime lastActivity(User user) {
        return Stream.of(user.getCreatedAt(), user.getLastLoginAt(), user.getConnectionTokenUsedAt())
                .filter(Objects::nonNull).max(LocalDateTime::compareTo).orElse(null);
    }

    /** The automatic cleanup: at most once per day, and never when TWOBINGO_CLEANUP_ENABLED is false. */
    public synchronized Optional<CleanupRun> runAutomatically() {
        if (!automaticEnabled) {
            logger.info("Automatic cleanup is off");
            return Optional.empty();
        }
        LocalDateTime today = LocalDateTime.now(clock).toLocalDate().atStartOfDay();
        if (cleanupRunRepository.existsByAutomaticTrueAndRunAtGreaterThanEqual(today)) {
            logger.info("Automatic cleanup already done today");
            return Optional.empty();
        }
        return Optional.of(run(true));
    }

    /**
     * Delete the old grids and accounts. Each one has its own transaction: a failure does not stop the others.
     * Synchronized: the admin and the daily job never run it at the same time.
     */
    public synchronized CleanupRun run(boolean automatic) {
        LocalDateTime gridLimit = gridLimit();
        LocalDateTime accountLimit = accountLimit();
        int deletedGrids = 0;
        int deletedAccounts = 0;
        int failures = 0;

        for (Long gridId : gridRepository.findArchivedInactiveSince(gridLimit).stream().map(Grid::getId).toList()) {
            try {
                if (Boolean.TRUE.equals(transaction.execute(status -> deleteOldGrid(gridId, gridLimit)))) {
                    deletedGrids++;
                    logger.info("Cleanup: archived grid {} deleted", gridId);
                }
            } catch (RuntimeException e) {
                failures++;
                logger.error("Cleanup: grid {} could not be deleted", gridId, e);
            }
        }
        for (Long userId : userRepository.findInactiveSince(accountLimit).stream().map(User::getId).toList()) {
            try {
                Integer grids = transaction.execute(status -> deleteOldAccount(userId, accountLimit));
                if (grids != null) {
                    deletedAccounts++;
                    deletedGrids += grids;
                    logger.info("Cleanup: account {} deleted with its {} grid(s)", userId, grids);
                }
            } catch (RuntimeException e) {
                failures++;
                logger.error("Cleanup: account {} could not be deleted", userId, e);
            }
        }
        logger.info("Cleanup done: {} grid(s) and {} account(s) deleted, {} failure(s)", deletedGrids,
                deletedAccounts, failures);
        return cleanupRunRepository.save(
                new CleanupRun(LocalDateTime.now(clock), automatic, deletedGrids, deletedAccounts, failures));
    }

    /** False if the grid was used, unarchived or deleted since the list was read. */
    private boolean deleteOldGrid(Long gridId, LocalDateTime limit) {
        Optional<Grid> grid = gridRepository.lockIfArchivedInactiveSince(gridId, limit);
        grid.ifPresent(this::deleteGrid);
        return grid.isPresent();
    }

    /** The number of deleted grids, or null if the account was used or deleted since the list was read. */
    private Integer deleteOldAccount(Long userId, LocalDateTime limit) {
        Optional<User> found = userRepository.lockIfInactiveSince(userId, limit);
        if (found.isEmpty()) {
            return null;
        }
        User user = found.get();
        List<Grid> grids = gridRepository.findByCreator(user);
        grids.forEach(this::deleteGrid);
        gridRepository.flush();

        // the games played in the grids of other users: these grids stay, without this player
        List<Participation> participations = participationRepository.findByUseraccount(user);
        participationRepository.deleteAll(participations);
        participationRepository.flush();
        participations.stream().map(participation -> participation.getGrid().getId()).distinct()
                .forEach(gridSyncService::notifyGridUpdated);

        userRepository.delete(user);
        return grids.size();
    }

    /** The players who have the grid open are notified after the commit (see GridSyncService). */
    private void deleteGrid(Grid grid) {
        gridRepository.delete(grid);
        gridSyncService.notifyGridDeleted(grid.getId());
    }
}
