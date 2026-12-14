package com.twobingo.model;

/**
 * How players can join a grid (see docs/technical/participation.md).
 */
public enum JoinMode {
    /** Anyone with the share link joins immediately (participation APPROVED). */
    OPEN,
    /** Joining creates a PENDING participation that the creator must approve. */
    APPROVAL
}
