package com.twobingo.dto;

import com.twobingo.model.CleanupRun;

import java.time.LocalDateTime;
import java.util.List;

/** What the admin sees before a cleanup (TB-16): the rules, what would be deleted now, and the last run. */
public record CleanupStatus(boolean automatic, int archivedGridMonths, int inactiveAccountYears,
        List<GridCandidate> grids, List<AccountCandidate> accounts, Run lastRun) {

    public record GridCandidate(Long id, String name, String creatorUsername, LocalDateTime lastActivityAt) {
    }

    /** @param gridCount number of grids created by the account: they are deleted with it */
    public record AccountCandidate(Long id, String username, LocalDateTime lastActivityAt, long gridCount) {
    }

    public record Run(LocalDateTime runAt, boolean automatic, int deletedGrids, int deletedAccounts, int failures) {

        public static Run of(CleanupRun run) {
            return new Run(run.getRunAt(), run.isAutomatic(), run.getDeletedGrids(), run.getDeletedAccounts(),
                    run.getFailures());
        }
    }
}
