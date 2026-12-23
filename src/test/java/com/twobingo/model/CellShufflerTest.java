package com.twobingo.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class CellShufflerTest {

    @ParameterizedTest
    @ValueSource(ints = { 1, 3, 4, 5 })
    void shuffledPositions_hasEachPositionOnce(int size) {
        assertThat(CellShuffler.shuffledPositions(size, 42L))
                .containsExactlyInAnyOrderElementsOf(IntStream.rangeClosed(1, size * size).boxed().toList());
    }

    @Test
    void shuffledPositions_playersWhoJoinOneAfterTheOther_haveVariedOrders() {
        Set<List<Integer>> orders = new HashSet<>();
        Set<Integer> firstCells = new HashSet<>();
        for (long participationId = 1; participationId <= 100; participationId++) {
            List<Integer> order = CellShuffler.shuffledPositions(4, participationId);
            orders.add(order);
            firstCells.add(order.get(0));
        }
        assertThat(orders).hasSize(100);
        assertThat(firstCells).hasSizeGreaterThan(12);
    }

    /** The order is not saved: if this test fails, the players of the running games would see their cells move. */
    @Test
    void shuffledPositions_neverChangesForAParticipation() {
        assertThat(CellShuffler.shuffledPositions(3, 1L)).containsExactly(9, 4, 8, 7, 5, 2, 3, 1, 6);
    }
}
