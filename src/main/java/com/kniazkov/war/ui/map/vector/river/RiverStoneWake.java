package com.kniazkov.war.ui.map.vector.river;

import java.awt.geom.AffineTransform;

/** Округлённая исходная SVG трансформация направленных следов вокруг камня. */
record RiverStoneWake(double x, double y, double angle, double scale) {
    static RiverStoneWake of(RiverStoneCandidate stone, double direction) {
        return new RiverStoneWake(tenth(stone.x()), tenth(stone.y()), tenth(direction * 57.2958),
                tenth(Math.min(stone.radius(), 2.6)));
    }

    AffineTransform transform() {
        var result = AffineTransform.getTranslateInstance(x, y);
        result.rotate(Math.toRadians(angle));
        result.scale(scale, scale);
        return result;
    }

    static double tenth(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
