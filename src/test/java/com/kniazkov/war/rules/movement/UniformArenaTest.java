package com.kniazkov.war.rules.movement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.PriorityQueue;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет идентичность меток, точный порядок очереди и жёсткую границу арены. */
final class UniformArenaTest {
    @Test
    void replacedBestNeverOverwritesPredecessorOrEarlierLabel() {
        var arena = new UniformArena(4, 4);
        assertTrue(arena.accept(1, 0, 5, 0, 0, 0));
        assertTrue(arena.accept(2, 1, 6, 0, 0, 1));
        assertTrue(arena.accept(1, 0, 5, 2, 1, 2));
        assertEquals(3, arena.best(1));
        assertEquals(1, arena.parent(2));
        assertEquals(0, arena.benefit(1));
        assertEquals(2, arena.benefit(3));
        assertEquals(1, arena.heap().remove());
        assertEquals(3, arena.heap().remove());
        assertEquals(2, arena.heap().remove());
        assertTrue(arena.heap().isEmpty());
        assertTrue(arena.accept(3, 2, 7, 1, 0, 3));
        assertFalse(arena.accept(2, 4, 8, 2, 1, 4));
        assertEquals(2, arena.best(2));
        assertEquals(4, arena.rows());
        assertEquals(4, arena.heap().remove());
    }

    @Test
    void signedExtremePreferenceAndOrderMatchOriginalObjectRules() {
        var arena = new UniformArena(1, 125);
        var labels = new ArrayList<Label>();
        var old = Comparator.comparingInt(UniformRouteSearch.Node::cost)
                .thenComparing(Comparator.comparingInt(UniformRouteSearch.Node::overlap).reversed())
                .thenComparing(Comparator.comparingInt(UniformRouteSearch.Node::benefit).reversed());
        for (int cost : List.of(Integer.MIN_VALUE, 0, Integer.MAX_VALUE)) {
            for (int benefit : List.of(Integer.MIN_VALUE, 0, Integer.MAX_VALUE)) {
                for (int overlap : List.of(Integer.MIN_VALUE, 0, Integer.MAX_VALUE)) {
                    var node = new UniformRouteSearch.Node(0, null, cost, benefit, overlap, labels.size());
                    labels.add(append(arena, node));
                }
            }
        }
        for (var left : labels) {
            for (var right : labels) {
                assertEquals(old.compare(left.node(), right.node()), arena.comparePreference(left.row(), right.row()));
            }
        }
    }

    @Test
    void heapMatchesJavaPriorityQueueForShuffledSignedBoundariesAndEqualSerial() {
        var arena = new UniformArena(1, 64);
        var labels = new ArrayList<Label>();
        for (int cost : List.of(Integer.MIN_VALUE, -1, 0, 1, Integer.MAX_VALUE)) {
            for (long number : List.of(Long.MIN_VALUE, -1L, 0L, 1L, Long.MAX_VALUE)) {
                var node = new UniformRouteSearch.Node(0, null, cost, labels.size(), 0, number);
                labels.add(append(arena, node));
            }
        }
        labels.add(append(arena, new UniformRouteSearch.Node(0, null, 0, 2, 3, 0)));
        labels.add(append(arena, new UniformRouteSearch.Node(0, null, Integer.MAX_VALUE, 2, 3, Long.MAX_VALUE)));
        for (int seed : List.of(7, 19, 41)) {
            Collections.shuffle(labels, new Random(seed));
            compareQueue(arena, labels);
        }
    }

    private static void compareQueue(UniformArena arena, List<Label> labels) {
        var comparator = Comparator.comparingInt((Label label) -> label.node().cost())
                .thenComparingLong(label -> label.node().serial());
        var old = new PriorityQueue<>(comparator);
        for (var label : labels) {
            old.add(label);
            assertTrue(arena.heap().add(label.row()));
            if (old.size() > 7) {
                assertEquals(old.remove().row(), arena.heap().remove());
            }
        }
        while (!old.isEmpty()) {
            assertEquals(old.remove().row(), arena.heap().remove());
        }
        assertTrue(arena.heap().isEmpty());
    }

    @Test
    void capacityAndLogicalResetBoundRowsAndHeapWithoutLeakingOldIdentity() {
        var arena = new UniformArena(1, UniformArena.LIMIT);
        for (int row = 1; row <= UniformArena.LIMIT; row++) {
            assertTrue(arena.accept(0, row - 1, row, 2, 3, Long.MAX_VALUE - row));
            assertEquals(row, arena.best(0));
        }
        assertEquals(UniformArena.LIMIT, arena.heap().size());
        assertFalse(arena.heap().add(1));
        assertFalse(arena.accept(0, UniformArena.LIMIT, 0, 0, 0, 0));
        assertEquals(UniformArena.LIMIT, arena.rows());
        assertEquals(UniformArena.LIMIT, arena.best(0));
        arena.reset();
        assertEquals(0, arena.rows());
        assertEquals(0, arena.best(0));
        assertTrue(arena.heap().isEmpty());
        assertThrows(NoSuchElementException.class, arena.heap()::remove);
        assertThrows(AssertionError.class, () -> arena.parent(UniformArena.LIMIT));
        assertTrue(arena.accept(0, 0, -1, -2, -3, Long.MIN_VALUE));
        assertEquals(1, arena.best(0));
        assertEquals(0, arena.parent(1));
        assertEquals(-1, arena.cost(1));
        assertEquals(-2, arena.benefit(1));
        assertEquals(-3, arena.overlap(1));
        assertEquals(1, arena.heap().remove());
    }

    private static Label append(UniformArena arena, UniformRouteSearch.Node node) {
        int row = arena.append(node.cell(), 0, node.cost(), node.benefit(), node.overlap(), node.serial());
        assertTrue(row > 0);
        return new Label(row, node);
    }

    private record Label(int row, UniformRouteSearch.Node node) {
    }
}
