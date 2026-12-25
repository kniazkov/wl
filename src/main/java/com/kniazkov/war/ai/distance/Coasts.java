package com.kniazkov.war.ai.distance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.HashSet;
import java.util.Set;

/** Связные области неизменяемой карты. Мост принадлежит и суше, и водному пути. */
public final class Coasts {
    private final MovementGraph graph;
    private final int[] land;
    private final int[] water;
    private final Set<Shore> shores = new HashSet<>();

    Coasts(MovementGraph graph) {
        this.graph = graph;
        land = partition(MovementProfile.LAND);
        water = partition(MovementProfile.SHIP);
        for (int v = 0; v < graph.area(); v++) {
            if (water[v] != 0 && land[v] == 0) {
                connect(v);
            }
        }
    }

    private int[] partition(MovementProfile profile) {
        var labels = new int[graph.area()];
        var queue = new int[graph.area()];
        for (int vertex = 0; vertex < graph.area(); vertex++) {
            if (labels[vertex] == 0 && graph.cost(profile, vertex) > 0) {
                fill(vertex, profile, labels, queue);
            }
        }
        return labels;
    }

    private void fill(int start, MovementProfile profile, int[] labels, int[] queue) {
        labels[start] = start + 1;
        queue[0] = start;
        int end = 1;
        for (int i = 0; i < end; i++) {
            int v = queue[i];
            for (int j = 0; j < graph.degree(v); j++) {
                int next = graph.neighbor(v, j);
                if (labels[next] == 0 && graph.cost(profile, next) > 0) {
                    labels[next] = labels[start];
                    queue[end++] = next;
                }
            }
        }
    }

    private void connect(int v) {
        for (int i = 0; i < graph.degree(v); i++) {
            int bank = graph.neighbor(v, i);
            if (land[bank] != 0) {
                shores.add(new Shore(water[v], land[bank]));
            }
        }
    }

    /**
     * {@return номер водоёма или ноль за его пределами}
     * @param cell клетка карты
     */
    public int sea(Cell cell) {
        return water[graph.vertex(cell)];
    }

    /**
     * {@return связаны ли точки путём по суше без учёта войск и стражей руин}
     * @param first первая точка
     * @param second вторая точка
     */
    public boolean connected(Cell first, Cell second) {
        int area = land[graph.vertex(first)];
        return area != 0 && area == land[graph.vertex(second)];
    }

    /**
     * {@return можно ли высадиться на участке суши через указанный водоём}
     * @param sea номер водоёма
     * @param site точка на суше
     */
    public boolean serves(int sea, Cell site) {
        return shores.contains(new Shore(sea, land[graph.vertex(site)]));
    }

    private record Shore(int sea, int land) {
    }
}
