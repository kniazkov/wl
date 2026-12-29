package com.kniazkov.war.ui.map.vector.river;

import java.util.Arrays;

/** Каноническая метрическая координата без предположения о направлении течения. */
final class RiverArcDistances {
    private RiverArcDistances() {
    }

    static double[] from(RiverArcGraph graph) {
        double[] distances = new double[graph.size()];
        Arrays.fill(distances, Double.POSITIVE_INFINITY);
        var heap = new RiverArcHeap(graph.size());
        // Минимальная мировая вершина каждой компоненты — начало
        // координат. Для цикла расстояние складывается в точке встречи.
        for (int root = 0; root < graph.size(); root++) {
            RiverCancellation.check();
            if (!Double.isFinite(distances[root])) {
                distances[root] = 0;
                heap.decrease(root, distances);
                advance(graph, heap, distances);
            }
        }
        return distances;
    }

    private static void advance(RiverArcGraph graph, RiverArcHeap heap, double[] distances) {
        while (!heap.empty()) {
            RiverCancellation.check();
            int node = heap.remove(distances);
            for (int i = graph.first(node); i < graph.end(node); i++) {
                int next = graph.neighbor(i);
                double value = distances[node] + graph.length(node, next);
                if (value < distances[next]) {
                    distances[next] = value;
                    heap.decrease(next, distances);
                }
            }
        }
    }
}
