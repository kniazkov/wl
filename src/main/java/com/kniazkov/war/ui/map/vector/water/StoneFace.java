package com.kniazkov.war.ui.map.vector.water;

import java.awt.Color;
import java.util.List;

/** Один замкнутый слой камня; все мировые вершины округлены независимо до десятых. */
record StoneFace(Color color, float opacity, boolean arc, List<BankPolygon.Point> points) {
    static StoneFace polygon(int rgb, float opacity, BankPolygon.Point... points) {
        return new StoneFace(new Color(rgb), opacity, false, List.of(points));
    }

    static StoneFace arc(BankPolygon.Point... points) {
        return new StoneFace(new Color(0xe1fff9), .78f, true, List.of(points));
    }

    void append(ShoreDetailPath path) {
        var start = points.getFirst();
        path.moveTo(start.x() / 10.0, start.y() / 10.0);
        int first = 1;
        if (arc) {
            var control = points.get(1);
            var end = points.get(2);
            path.quadTo(control.x() / 10.0, control.y() / 10.0, end.x() / 10.0, end.y() / 10.0);
            first = 3;
        }
        for (int i = first; i < points.size(); i++) {
            var point = points.get(i);
            path.lineTo(point.x() / 10.0, point.y() / 10.0);
        }
        path.close();
    }
}
