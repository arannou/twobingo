package com.twobingo.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * Order of the cells of a player in a {@link CellOrder#RANDOM} grid (TB-20).
 *
 * The order is not saved: it is computed from the id of the participation, so it is the same after a reload, on another
 * device, and when a guest creates an account. Changing this algorithm changes the order of all the running games.
 */
public final class CellShuffler {

    /** Spreads the ids: {@link Random} gives similar first values for seeds that follow each other. */
    private static final long SEED_FACTOR = 0x9E3779B97F4A7C15L;

    private CellShuffler() {
    }

    /**
     * The positions 1 to size x size in the order of this player: the first place shows the cell whose position is
     * the first value, and so on. It uses the positions and not the cells, so editing a text does not move the cells.
     */
    public static List<Integer> shuffledPositions(int size, long participationId) {
        List<Integer> positions = new ArrayList<>(IntStream.rangeClosed(1, size * size).boxed().toList());
        Collections.shuffle(positions, new Random(participationId * SEED_FACTOR));
        return positions;
    }
}
