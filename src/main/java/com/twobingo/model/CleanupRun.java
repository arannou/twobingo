package com.twobingo.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One run of the cleanup of the old data (TB-16). */
@Entity
@Table(name = "cleanup_run")
public class CleanupRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_at", nullable = false)
    private LocalDateTime runAt;

    /** True for the daily job, false when the admin started it. */
    @Column(name = "is_automatic", nullable = false)
    private boolean automatic;

    /** All the deleted grids, also the ones of the deleted accounts. */
    @Column(name = "deleted_grids", nullable = false)
    private int deletedGrids;

    @Column(name = "deleted_accounts", nullable = false)
    private int deletedAccounts;

    /** Grids and accounts that could not be deleted. */
    @Column(nullable = false)
    private int failures;

    public CleanupRun() {
    }

    public CleanupRun(LocalDateTime runAt, boolean automatic, int deletedGrids, int deletedAccounts, int failures) {
        this.runAt = runAt;
        this.automatic = automatic;
        this.deletedGrids = deletedGrids;
        this.deletedAccounts = deletedAccounts;
        this.failures = failures;
    }

    public Long getId() {
        return id;
    }

    public LocalDateTime getRunAt() {
        return runAt;
    }

    public boolean isAutomatic() {
        return automatic;
    }

    public int getDeletedGrids() {
        return deletedGrids;
    }

    public int getDeletedAccounts() {
        return deletedAccounts;
    }

    public int getFailures() {
        return failures;
    }
}
