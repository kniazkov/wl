package com.kniazkov.war.ui.map.vector.river;

import java.util.function.DoubleBinaryOperator;

/** Десять диагональных проб рельефа, не ограниченных границей рабочего региона. */
final class RiverShadow {
    private static final int GUARD = 4;

    private RiverShadow() {
    }

    static double at(RiverPerspective perspective, DoubleBinaryOperator noise, int x, int y) {
        var geography = perspective.geometry().topology().geography();
        return at((u, v) -> {
            double channel = perspective.sample(u, v).distance();
            // Воды на траектории недостаточно, чтобы отбрасывать тень.
            return channel > -.4 ? null : RiverWeights.at(geography, u, v);
        }, noise, x, y);
    }

    static double at(Source source, DoubleBinaryOperator noise, int x, int y) {
        double shadow = 0;
        double heightNoise = noise.applyAsDouble((x + GUARD) / 8.0, (y + GUARD) / 6.0) * 2;
        for (int j = 1; j <= 20; j += 2) {
            if (x + GUARD > j && y + GUARD > j * .64) {
                var weights = source.bank(x - j, y - (int) Math.round(j * .64));
                if (weights != null) {
                    double height = 3.2 + 16 * (double) weights.stone() + 9 * (double) weights.wood()
                            + 7 * (double) weights.hill() + heightNoise;
                    shadow = Math.max(shadow, RiverMaterialPoint.bound((height - j) * .18));
                }
            }
        }
        return shadow;
    }

    @FunctionalInterface
    interface Source {
        // null означает покрытую водой точку, не отбрасывающую тени.
        RiverWeights bank(int x, int y);
    }
}
