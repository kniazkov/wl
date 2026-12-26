package com.kniazkov.war.rules.movement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет прежний компаратор меток при равенстве, крайних значениях и разных serial. */
final class UniformLabelTest {
    @Test
    void primitiveComparisonMatchesOriginalComparatorEvenAtIntegerBounds() {
        var old = Comparator.comparingInt(UniformRouteSearch.Node::cost)
                .thenComparing(Comparator.comparingInt(UniformRouteSearch.Node::overlap).reversed())
                .thenComparing(Comparator.comparingInt(UniformRouteSearch.Node::benefit).reversed());
        var nodes = nodes();
        for (var left : nodes) {
            for (var right : nodes) {
                assertEquals(Integer.signum(old.compare(left, right)), Integer.signum(left.comparePreference(
                        right.cost(), right.benefit(), right.overlap())));
            }
        }
    }

    @Test
    void directQueueOrderMatchesOldChainAcrossSignedBoundsAndEqualLabels() {
        var old = Comparator.comparingInt(UniformRouteSearch.Node::cost)
                .thenComparingLong(UniformRouteSearch.Node::serial);
        var labels = queueNodes();
        for (var left : labels) {
            for (var right : labels) {
                int actual = UniformRouteSearch.compareOrder(left, right);
                assertEquals(old.compare(left, right), actual);
                assertEquals(actual, -UniformRouteSearch.compareOrder(right, left));
                for (var third : labels) {
                    if (actual <= 0 && UniformRouteSearch.compareOrder(right, third) <= 0) {
                        assertTrue(UniformRouteSearch.compareOrder(left, third) <= 0);
                    }
                }
            }
        }
    }

    @Test
    void identicalQueueExtractionIncludesEqualSerialAndDifferentPredecessorIdentity() {
        var old = Comparator.comparingInt(UniformRouteSearch.Node::cost)
                .thenComparingLong(UniformRouteSearch.Node::serial);
        var labels = queueNodes();
        for (int seed : List.of(7, 19, 41)) {
            Collections.shuffle(labels, new Random(seed));
            var legacy = new PriorityQueue<>(old);
            var direct = new PriorityQueue<>(UniformRouteSearch.queueOrder(256));
            legacy.addAll(labels);
            direct.addAll(labels);
            while (!legacy.isEmpty()) {
                // Даже при двух равных метках обе очереди возвращают ту же неизменяемую метку.
                assertSame(legacy.remove(), direct.remove());
            }
            assertTrue(direct.isEmpty());
        }
    }

    @Test
    void directComparatorIsSelectedOnlyForLargeMapWithoutChangingOrder() {
        var old = Comparator.comparingInt(UniformRouteSearch.Node::cost)
                .thenComparingLong(UniformRouteSearch.Node::serial);
        assertSame(UniformRouteSearch.queueOrder(64), UniformRouteSearch.queueOrder(128));
        assertNotSame(UniformRouteSearch.queueOrder(64), UniformRouteSearch.queueOrder(256));
        var labels = queueNodes();
        for (int size : List.of(64, 128, 256)) {
            var actual = UniformRouteSearch.queueOrder(size);
            for (var left : labels) {
                for (var right : labels) {
                    assertEquals(old.compare(left, right), actual.compare(left, right));
                }
            }
        }
    }

    private static List<UniformRouteSearch.Node> queueNodes() {
        var labels = new ArrayList<UniformRouteSearch.Node>();
        for (int cost : List.of(Integer.MIN_VALUE, -1, 0, 1, Integer.MAX_VALUE)) {
            for (long serial : List.of(Long.MIN_VALUE, -1L, 0L, 1L, Long.MAX_VALUE)) {
                labels.add(new UniformRouteSearch.Node(labels.size(), null, cost, 0, 0, serial));
            }
        }
        labels.add(new UniformRouteSearch.Node(100, labels.getFirst(), 0, 2, 3, 0));
        labels.add(new UniformRouteSearch.Node(101, labels.getLast(), Integer.MAX_VALUE, 1, 2, Long.MAX_VALUE));
        return labels;
    }

    private static List<UniformRouteSearch.Node> nodes() {
        var result = new ArrayList<UniformRouteSearch.Node>();
        var values = List.of(Integer.MIN_VALUE, -1, 0, 1, Integer.MAX_VALUE);
        for (int cost : values) {
            for (int overlap : values) {
                for (int benefit : values) {
                    result.add(new UniformRouteSearch.Node(0, null, cost, benefit, overlap, result.size()));
                }
            }
        }
        result.add(new UniformRouteSearch.Node(1, result.getFirst(), 0, 0, 0, Long.MAX_VALUE));
        result.add(new UniformRouteSearch.Node(2, result.getLast(), 0, 0, 0, Long.MIN_VALUE));
        return result;
    }
}
