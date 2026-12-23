package com.twobingo.model;

/**
 * In which order the players see the cells of a grid (TB-20).
 */
public enum CellOrder {
    /** Every player sees the cells in the order chosen by the creator. */
    FIXED,
    /** Each player has their own order, which never changes (see {@link CellShuffler}). */
    RANDOM
}
