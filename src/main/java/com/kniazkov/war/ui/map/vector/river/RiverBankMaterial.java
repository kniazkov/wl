package com.kniazkov.war.ui.map.vector.river;

import java.util.function.DoubleBinaryOperator;

/** Размер и четыре береговых материала с разной видимостью ближней и дальней кромки. */
final class RiverBankMaterial {
    private RiverBankMaterial() {
    }

    static double bank(RiverMaterialPoint p, DoubleBinaryOperator noise, double limit) {
        double plain = RiverMaterialPoint.bound(1 - p.stone() - p.hill() - p.wood());
        double land = 3.6 + plain * (6 + 2.2 * p.breaks(noise) + 1.8 * p.tide(noise))
                + p.hill() * 6.1 + 1.7 * p.stone() + p.grain(noise) * .8 + p.fine(noise) * .66;
        // Видимая дальняя стенка шире, ближняя скрывается собственным краем.
        double river = .72 + p.face() * (2.9 + 3.4 * p.hill() + 1.7 * p.wood()
                + 1.6 * p.stone() + 2 * p.breaks(noise)) + .53 * p.grain(noise);
        double size = land * (1 - p.inland()) + river * p.inland();
        return Math.clamp(1 + p.distance() / size, 0, limit);
    }

    static double sand(RiverMaterialPoint p, DoubleBinaryOperator noise) {
        return (1 - p.inland() * .94) * bank(p, noise, 1)
                * RiverMaterialPoint.bound(1.23 - 1.24 * p.stone() - 1.3 * p.wood()
                        - .75 * p.hill() + .17 * p.fine(noise) + .12 * p.grain(noise));
    }

    static double cliff(RiverMaterialPoint p, DoubleBinaryOperator noise) {
        return bank(p, noise, 1) * RiverMaterialPoint.bound(p.stone() * 1.4 + .23 * p.hill()
                + p.hill() * .15 * p.breaks(noise) + .065 * p.grain(noise));
    }

    static double fringe(RiverMaterialPoint p, DoubleBinaryOperator noise) {
        double plain = RiverMaterialPoint.bound(1 - p.stone() - p.hill() - p.wood());
        return bank(p, noise, 1) * RiverMaterialPoint.bound(p.wood() * 1.48 + .13 * p.fine(noise)
                + p.inland() * (.5 * plain + .2 * p.hill()));
    }
}
