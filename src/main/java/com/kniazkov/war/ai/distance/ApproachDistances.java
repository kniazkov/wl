package com.kniazkov.war.ai.distance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.core.turn.Computation;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.PriorityQueue;
import java.util.Queue;

/**
 * Обратный поиск Дейкстры от всех доступных клеток первого кольца каждой цели.
 * При равных затратах предпочтение получает цель с меньшим номером в упорядоченном списке.
 */
final class ApproachDistances implements NearestField {
    private static final int UNREACHABLE = Integer.MAX_VALUE;
    private static final int INSIDE_TARGET = -1;

    private final MovementGraph graph;
    private final List<Cell> targetIds;
    private final int[] distances;
    private final short[] ranks;

    ApproachDistances(MovementGraph graph, List<Cell> targetIds, MovementProfile profile) {
        this.graph = graph;
        this.targetIds = List.copyOf(targetIds);
        distances = new int[targetIds.isEmpty() ? 0 : graph.area()];
        ranks = new short[targetIds.size() > 1 ? graph.area() : 0];
        Arrays.fill(distances, UNREACHABLE);
        for (Cell id : targetIds) {
            distances[graph.vertex(id)] = INSIDE_TARGET;
        }
        var queue = new PriorityQueue<>(Comparator.comparingInt(Step::distance).thenComparingInt(Step::rank));
        for (int rank = 0; rank < targetIds.size(); rank++) {
            int target = graph.vertex(targetIds.get(rank));
            visitNeighbors(target, 0, rank, profile, queue);
        }
        while (!queue.isEmpty()) {
            Computation.checkpoint();
            Step step = queue.remove();
            int vertex = step.vertex();
            if (step.distance() == distances[vertex] && step.rank() == rankAt(vertex)) {
                // При движении от соседа к текущей клетке оплачивается вход в текущую.
                int distance = step.distance() + graph.cost(profile, vertex);
                visitNeighbors(vertex, distance, step.rank(), profile, queue);
            }
        }
    }

    @Override
    public OptionalInt from(Cell start) {
        int vertex = graph.vertex(start);
        return reachable(vertex) ? OptionalInt.of(distances[vertex]) : OptionalInt.empty();
    }

    @Override
    public Optional<MapObject> targetFrom(Cell start) {
        int vertex = graph.vertex(start);
        return reachable(vertex) ? graph.target(targetIds.get(rankAt(vertex))) : Optional.empty();
    }

    private boolean reachable(int vertex) {
        return distances.length > 0 && distances[vertex] != UNREACHABLE && distances[vertex] != INSIDE_TARGET;
    }

    private int rankAt(int vertex) {
        // На карте 256 × 256 номера от 0 до 65 535 помещаются в беззнаковые 16 бит.
        return ranks.length == 0 ? 0 : Short.toUnsignedInt(ranks[vertex]);
    }

    private boolean better(int vertex, int distance, int rank) {
        int previous = distances[vertex];
        return distance < previous || (distance == previous && rank < rankAt(vertex));
    }

    private void visitNeighbors(int vertex, int distance, int rank, MovementProfile profile, Queue<Step> queue) {
        for (int index = 0; index < graph.degree(vertex); index++) {
            int neighbor = graph.neighbor(vertex, index);
            if (better(neighbor, distance, rank) && graph.cost(profile, neighbor) > 0) {
                distances[neighbor] = distance;
                if (ranks.length > 0) {
                    ranks[neighbor] = (short) rank;
                }
                queue.add(new Step(neighbor, distance, rank));
            }
        }
    }

    private record Step(int vertex, int distance, int rank) {
    }
}
