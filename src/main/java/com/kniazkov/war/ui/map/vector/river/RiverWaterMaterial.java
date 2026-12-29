package com.kniazkov.war.ui.map.vector.river;

import java.util.function.DoubleBinaryOperator;

/** Глубина и пять водных вкладов, без генерации графических бликов. */
final class RiverWaterMaterial {
    private RiverWaterMaterial() {
    }

    static double depth(RiverMaterialPoint p, DoubleBinaryOperator noise) {
        double chop = noise.applyAsDouble(p.x() / 18 + 90, p.y() / 5);
        double flow = 3.1 * p.rip(noise) + 1.6 * p.fine(noise) + 4.8 * chop
                + 8 * noise.applyAsDouble(p.x() / 38, p.y() / 14)
                + 16 * noise.applyAsDouble(p.x() / 81, p.y() / 55);
        double open = Math.max(.01, p.distance() * (.93 + (.5 * p.hill() + .44 * p.wood() + 1.28 * p.stone())
                * RiverMaterialPoint.bound((90 - p.distance()) / 65))
                + flow * RiverMaterialPoint.bound(p.distance() / 34));
        if (p.inland() <= 0) {
            return open;
        }
        // Исходный depth[k] уже записан в Float32 до речного смешивания.
        return Math.max(.01, (float) open * (1 - p.inland()) + channelDepth(p, noise) * p.inland());
    }

    private static double channelDepth(RiverMaterialPoint p, DoubleBinaryOperator noise) {
        double u = p.travel();
        double v = p.transverse();
        double s = noise.applyAsDouble(u / 18, v / 2.3)
                + .63 * noise.applyAsDouble(u / 7, v / 1.24) + .49 * noise.applyAsDouble(u / 32, v / 6);
        double run = noise.applyAsDouble(u / 38, 3.7) + .53 * noise.applyAsDouble(u / 14, 1.3);
        return 16 + 6 * run + 1.03 * p.distance() + 2.7 * s
                + 3.1 * noise.applyAsDouble(p.x() / 9, p.y() / 2) + 1.3 * p.stone();
    }

    static double cast(RiverMaterialPoint p, DoubleBinaryOperator noise, double shadow) {
        return p.inland() * RiverMaterialPoint.bound(.11 + .55 * shadow + .25 * p.stone() + .12 * p.wood()
                + .1 * p.rip(noise) + .1 * noise.applyAsDouble(p.x() / 12, p.y() / 3));
    }

    static double gloss(RiverMaterialPoint p, DoubleBinaryOperator noise, double shadow) {
        return p.inland() * RiverMaterialPoint.bound(.42 + .32 * noise.applyAsDouble(p.x() / 13, p.y() / 2.2)
                + .25 * noise.applyAsDouble(p.x() / 28, p.y() / 6) - .44 * shadow);
    }

    static double shade(RiverMaterialPoint p, DoubleBinaryOperator noise) {
        double coastal = RiverMaterialPoint.bound((1 - p.distance()
                / (4 + 8 * p.stone() + 7 * p.wood() + 2.5 * p.hill()))
                * (.08 + .5 * p.hill() + .93 * p.stone() + .95 * p.wood()) + .08 * p.rip(noise));
        return Math.max(coastal, p.inland() * RiverMaterialPoint.bound((1 - p.distance() / 5) * .63
                + noise.applyAsDouble(p.x() / 6, p.y() / 5) * .06));
    }

    static double surf(RiverMaterialPoint p, DoubleBinaryOperator noise) {
        return (1 - p.inland() * .92) * RiverMaterialPoint.bound(1 - p.distance()
                / (1.6 + 1.2 * p.stone() + .65 * p.hill()) + .33 * p.rip(noise) + .17 * p.grain(noise));
    }
}
