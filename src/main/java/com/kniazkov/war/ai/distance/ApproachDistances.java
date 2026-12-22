package com.kniazkov.war.ai.distance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.Arrays;
import java.util.Comparator;
import java.util.OptionalInt;
import java.util.PriorityQueue;

/**
 * Обратный поиск Дейкстры от всех доступных клеток первого кольца.
 * После завершения поиска остаются только граф и готовые расстояния.
 */
final class ApproachDistances implements DistanceField {
    private final MovementGraph graph;
    private final int[] distances;

    ApproachDistances(MovementGraph graph, int target, MovementProfile profile) {
        this.graph = graph;
        distances = new int[graph.area()];
        Arrays.fill(distances, Integer.MAX_VALUE);
        var queue = new PriorityQueue<>(Comparator.comparingInt(Step::distance));
        for (int index = 0; index < graph.degree(target); index++) {
            int start = graph.neighbor(target, index);
            if (graph.cost(profile, start) > 0) {
                distances[start] = 0;
                queue.add(new Step(start, 0));
            }
        }
        while (!queue.isEmpty()) {
            Step current = queue.remove();
            if (current.distance() == distances[current.vertex()]) {
                expand(current, target, profile, queue);
            }
        }
    }

    @Override
    public OptionalInt from(Cell start) {
        int value = distances[graph.vertex(start)];
        return value == Integer.MAX_VALUE ? OptionalInt.empty() : OptionalInt.of(value);
    }

    private void expand(Step current, int target, MovementProfile profile, PriorityQueue<Step> queue) {
        int vertex = current.vertex();
        // При прямом движении из предыдущей клетки оплачивается вход в текущую.
        int distance = current.distance() + graph.cost(profile, vertex);
        for (int index = 0; index < graph.degree(vertex); index++) {
            int previous = graph.neighbor(vertex, index);
            if (previous != target && distance < distances[previous] && graph.cost(profile, previous) > 0) {
                distances[previous] = distance;
                queue.add(new Step(previous, distance));
            }
        }
    }

    private record Step(int vertex, int distance) {
    }
}
