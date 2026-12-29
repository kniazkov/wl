package com.kniazkov.war.ui.map.vector.river;

import java.util.List;

/** Одна или две речные клетки с осевыми хордами и общими выходами. */
final class RiverSection {
    private static final double MOUTH_EXTENSION = 6;
    private final float[] segments;

    RiverSection(RiverTopology graph, int owner) {
        var ports = RiverPorts.collect(graph, owner);
        var strokes = new RiverStrokes();
        int pair = graph.partner(owner);
        if (pair >= 0) {
            wide(graph, owner, pair, ports, strokes);
        } else if (ports.size() == 2) {
            RiverCurve.add(strokes, ports.getFirst(), ports.getLast(), owner);
        } else {
            var center = RiverPoint.center(graph, owner, RiverPorts.NARROW);
            branch(center, ports, strokes);
        }
        for (var port : ports) {
            if (port.mouth()) {
                var direction = RiverTopology.CARDINAL.get(port.direction());
                var near = port.point();
                var far = near.shift(direction.dx() * MOUTH_EXTENSION, direction.dy() * MOUTH_EXTENSION);
                strokes.add(near, far, true);
            }
        }
        segments = strokes.finish();
    }

    private static void wide(RiverTopology graph, int owner, int pair, List<RiverPort> ports, RiverStrokes strokes) {
        var a = RiverPoint.center(graph, owner, RiverPorts.NARROW);
        var b = RiverPoint.center(graph, pair, RiverPorts.NARROW);
        var center = a.midpoint(b, RiverPorts.WIDE);
        // Широкий центральный радиус 23.5 покрывает оба центра,
        // расположенные на расстоянии 18. Не добавляем искусственные
        // боковые рукава к каждому центру.
        branch(center, ports, strokes);
    }

    private static void branch(RiverPoint center, List<RiverPort> ports, RiverStrokes strokes) {
        if (ports.isEmpty()) {
            strokes.add(center, center, false);
        }
        for (var port : ports) {
            strokes.add(center, port.point(), false);
        }
    }

    void project(RiverProjection projection, boolean onlyMouths) {
        for (int i = 0; i < segments.length; i += RiverStrokes.STRIDE) {
            if (!onlyMouths || segments[i + 6] > 0) {
                projection.consider(segments, i);
            }
        }
    }

    int chords() {
        return segments.length / RiverStrokes.STRIDE;
    }

    RiverPoint point(int chord, boolean last) {
        int offset = chord * RiverStrokes.STRIDE;
        int xy = offset + (last ? 2 : 0);
        return new RiverPoint(segments[xy], segments[xy + 1], segments[offset + (last ? 5 : 4)]);
    }

    long endpoint(int chord, boolean last) {
        int offset = chord * RiverStrokes.STRIDE + (last ? 2 : 0);
        return RiverArcKey.of(segments[offset], segments[offset + 1]);
    }

    void project(RiverPerspectiveProjection projection, float[] travel, boolean onlyMouths) {
        for (int i = 0; i < chords(); i++) {
            int offset = i * RiverStrokes.STRIDE;
            if (!onlyMouths || segments[offset + 6] > 0) {
                projection.consider(segments, offset, travel[2 * i], travel[2 * i + 1]);
            }
        }
    }

    long bytes() {
        return (long) segments.length * Float.BYTES;
    }
}
