package com.kniazkov.war.ui.map.vector.river;

import java.util.function.DoubleBinaryOperator;

/** Формулы ряби, ближнего и дальнего берега из river.html. */
final class RiverFieldMath {
    private RiverFieldMath() {
    }

    static double ripple(double x, double y, RiverChannelPoint point, double stone, DoubleBinaryOperator noise) {
        return 1.82 * noise.applyAsDouble(x / 16, y / 15)
                + (.91 + .45 * stone) * noise.applyAsDouble(x / 5, y / 5)
                + .36 * noise.applyAsDouble(x / 2.3, y / 2.1)
                + .47 * noise.applyAsDouble(point.travel() / 13, point.transverse() / 6);
    }

    static RiverBlend blend(double channel, double shore) {
        double factor = Math.clamp((channel - shore + 15) / 30, 0, 1);
        double inland = factor * Math.clamp((15 - shore) / 23, 0, 1);
        return new RiverBlend(shore + (channel - shore) * factor + 14 * factor * (1 - factor), inland);
    }

    static double bankFace(double previous, double next, double breaks) {
        return Math.clamp(.49 + (next - previous) * .47 + .12 * breaks, 0, 1);
    }
}
