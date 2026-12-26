package com.kniazkov.war.rules.movement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
