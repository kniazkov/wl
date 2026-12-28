package com.kniazkov.war.ui.map.vector.water;

/** Один скалярный вход материалов, без округления знакового расстояния до Float32. */
record ShoreMaterialPoint(double x, double y, double distance, double stone, double wood, double hill) {
    double bank(ShoreNoise noise, double limit) {
        double plain = bound(1 - stone - hill - wood);
        double size = 3.6 + plain * (6 + 2.2 * breaks(noise) + 1.8 * tide(noise))
                + hill * 6.1 + 1.7 * stone + grain(noise) * .8 + fine(noise) * .66;
        return Math.clamp(1 + distance / size, 0, limit);
    }

    double sand(ShoreNoise noise) {
        return bank(noise, 1) * bound(1.23 - 1.24 * stone - 1.3 * wood - .75 * hill
                + .17 * fine(noise) + .12 * grain(noise));
    }

    double cliff(ShoreNoise noise) {
        return bank(noise, 1) * bound(stone * 1.4 + .23 * hill + hill * .15 * breaks(noise)
                + .065 * grain(noise));
    }

    double fringe(ShoreNoise noise) {
        return bank(noise, 1) * bound(wood * 1.48 + .13 * fine(noise));
    }

    double depth(ShoreNoise noise) {
        double chop = noise.at(x / 18 + 90, y / 5);
        double flow = 3.1 * rip(noise) + 1.6 * fine(noise) + 4.8 * chop
                + 8 * noise.at(x / 38, y / 14) + 16 * noise.at(x / 81, y / 55);
        return Math.max(.01, distance * (.93 + (.5 * hill + .44 * wood + 1.28 * stone)
                * bound((90 - distance) / 65)) + flow * bound(distance / 34));
    }

    double shade(ShoreNoise noise) {
        return bound((1 - distance / (4 + 8 * stone + 7 * wood + 2.5 * hill))
                * (.08 + .5 * hill + .93 * stone + .95 * wood) + .08 * rip(noise));
    }

    double surf(ShoreNoise noise) {
        return bound(1 - distance / (1.6 + 1.2 * stone + .65 * hill)
                + .33 * rip(noise) + .17 * grain(noise));
    }

    private double grain(ShoreNoise noise) {
        return noise.at(x / 2.3, y / 2.1);
    }

    private double fine(ShoreNoise noise) {
        return noise.at(x / 5, y / 5);
    }

    private double breaks(ShoreNoise noise) {
        return noise.at(x / 16, y / 15);
    }

    private double tide(ShoreNoise noise) {
        return noise.at(x / 38 + 15, y / 32 + 10);
    }

    private double rip(ShoreNoise noise) {
        return noise.at(x / 8, y / 2);
    }

    private static double bound(double value) {
        return Math.clamp(value, 0, 1);
    }
}
