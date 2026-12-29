package com.kniazkov.war.ui.map.vector.river;

/** Неизменяемые продольные координаты концов хорд после освобождения временного графа. */
final class RiverArcIndex {
    private final float[][] travel;
    private final int chords;

    RiverArcIndex(RiverGeometry geometry) {
        chords = count(geometry);
        var graph = new RiverArcGraph(geometry, chords);
        var distances = RiverArcDistances.from(graph);
        travel = new float[geometry.sectionSlots()][];
        for (int i = 0; i < travel.length; i++) {
            RiverCancellation.check();
            var section = geometry.section(i);
            if (section != null) {
                travel[i] = phase(section, graph, distances);
            }
        }
    }

    private static int count(RiverGeometry geometry) {
        int total = 0;
        for (int i = 0; i < geometry.sectionSlots(); i++) {
            RiverCancellation.check();
            var section = geometry.section(i);
            if (section != null) {
                total += section.chords();
            }
        }
        return total;
    }

    private static float[] phase(RiverSection section, RiverArcGraph graph, double[] distances) {
        var values = new float[section.chords() * 2];
        for (int j = 0; j < section.chords(); j++) {
            values[j * 2] = (float) distances[graph.vertex(section.endpoint(j, false))];
            values[j * 2 + 1] = (float) distances[graph.vertex(section.endpoint(j, true))];
        }
        return values;
    }

    void project(RiverSection section, int index, RiverPerspectiveProjection query, boolean onlyMouths) {
        section.project(query, travel[index], onlyMouths);
    }

    float distance(int owner, int chord, boolean last) {
        return travel[owner][chord * 2 + (last ? 1 : 0)];
    }

    long bytes() {
        return 2L * Float.BYTES * chords;
    }

    long preparationBytes() {
        // 2S ключей, N<=2S смещений, 2S смежностей, N
        // расстояний и 2N индексов кучи, либо N курсоров заполнения.
        return 64L * chords + Integer.BYTES;
    }
}
