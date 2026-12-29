package com.kniazkov.war.ui.map.vector.river;

import java.util.Arrays;
import java.util.function.Consumer;

/** CSR граф хорд: физически совпадающие концы настоящих портов — одна вершина. */
final class RiverArcGraph {
    private final long[] keys;
    private final int vertices;
    private final int[] offsets;
    private final int[] neighbors;

    RiverArcGraph(RiverGeometry geometry, int chords) {
        keys = new long[2 * chords];
        int cursor = 0;
        for (int id = 0; id < geometry.sectionSlots(); id++) {
            RiverCancellation.check();
            var section = geometry.section(id);
            if (section != null) {
                for (int j = 0; j < section.chords(); j++) {
                    keys[cursor++] = section.endpoint(j, false);
                    keys[cursor++] = section.endpoint(j, true);
                }
            }
        }
        Arrays.sort(keys);
        vertices = unique(keys);
        offsets = new int[vertices + 1];
        neighbors = new int[2 * chords];
        each(geometry, section -> count(section, offsets));
        for (int i = 1; i < offsets.length; i++) {
            offsets[i] += offsets[i - 1];
        }
        var next = Arrays.copyOf(offsets, vertices);
        each(geometry, section -> fill(section, next));
    }

    private static int unique(long[] values) {
        int count = 0;
        for (long value : values) {
            if (count == 0 || values[count - 1] != value) {
                values[count++] = value;
            }
        }
        return count;
    }

    private static void each(RiverGeometry geometry, Consumer<RiverSection> action) {
        for (int i = 0; i < geometry.sectionSlots(); i++) {
            RiverCancellation.check();
            var section = geometry.section(i);
            if (section != null) {
                action.accept(section);
            }
        }
    }

    private void count(RiverSection section, int[] sizes) {
        for (int i = 0; i < section.chords(); i++) {
            sizes[vertex(section.endpoint(i, false)) + 1]++;
            sizes[vertex(section.endpoint(i, true)) + 1]++;
        }
    }

    private void fill(RiverSection section, int[] next) {
        for (int i = 0; i < section.chords(); i++) {
            int a = vertex(section.endpoint(i, false));
            int b = vertex(section.endpoint(i, true));
            neighbors[next[a]++] = b;
            neighbors[next[b]++] = a;
        }
    }

    int vertex(long key) {
        return Arrays.binarySearch(keys, 0, vertices, key);
    }

    int size() {
        return vertices;
    }

    int first(int vertex) {
        return offsets[vertex];
    }

    int end(int vertex) {
        return offsets[vertex + 1];
    }

    int neighbor(int index) {
        return neighbors[index];
    }

    double length(int a, int b) {
        return RiverArcKey.distance(keys[a], keys[b]);
    }
}
