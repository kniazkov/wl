package com.kniazkov.war.ui.map.vector.water;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/** Однократный обход ориентированных рёбер; не хранит объект на каждую сторону. */
final class WaterContours {
    private final WaterFaces faces;
    private final BitSet visited = new BitSet();
    private final BitSet predecessors = new BitSet();
    private final int[] path;

    WaterContours(WaterFaces faces) {
        this.faces = faces;
        path = new int[faces.shoreCount() + faces.mouthCount()];
    }

    List<WaterContour> build() {
        markPredecessors();
        var result = new ArrayList<WaterContour>();
        // Сначала открытые цепи с настоящего края мира. Потом циклы,
        // начиная с наименьшего ещё не посещённого номера стороны.
        append(result, true);
        append(result, false);
        return List.copyOf(result);
    }

    private void markPredecessors() {
        for (int id = 0; id < faces.slots(); id++) {
            checkpoint(id);
            if (faces.contains(id)) {
                int next = faces.next(id);
                if (next >= 0) {
                    if (predecessors.get(next)) {
                        throw new IllegalStateException("Два предшественника общей стороны воды");
                    }
                    predecessors.set(next);
                }
            }
        }
    }

    private void append(List<WaterContour> result, boolean open) {
        for (int start = 0; start < faces.slots(); start++) {
            checkpoint(start);
            if (faces.contains(start) && !visited.get(start) && open != predecessors.get(start)) {
                result.add(trace(start));
            }
        }
    }

    private WaterContour trace(int start) {
        int count = 0;
        int next = start;
        while (next >= 0 && !visited.get(next)) {
            checkpoint(count);
            visited.set(next);
            path[count++] = next;
            next = faces.next(next);
        }
        if (next >= 0 && next != start) {
            throw new IllegalStateException("Непоследовательная цепь берега");
        }
        return new WaterContour(faces, path, count, next == start);
    }

    private static void checkpoint(int index) {
        if ((index & 255) == 0) {
            WaterTopology.checkpoint();
        }
    }
}
