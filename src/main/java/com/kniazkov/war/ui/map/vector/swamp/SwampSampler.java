package com.kniazkov.war.ui.map.vector.swamp;

import java.util.List;
import java.util.function.DoubleBinaryOperator;

/** Численные формулы marshes(); воспроизводит порядок операций Float32 исходника. */
final class SwampSampler {
    private final SwampNoise noise;
    private final DoubleBinaryOperator shore;
    private final boolean landOnly;

    SwampSampler(SwampNoise noise, DoubleBinaryOperator shore, boolean landOnly) {
        this.noise = noise;
        this.shore = shore;
        this.landOnly = landOnly;
    }

    SwampPoint at(int column, int row, List<SwampPatch> patches) {
        int x = column + 4;
        int y = row + 4;
        double strength = 0;
        for (var patch : patches) {
            strength += patch.strength(x, y);
        }
        if (strength < .061) {
            return SwampPoint.DRY;
        }
        double distance = shore.applyAsDouble(column, row);
        // В игре положительная сторона реки и моря принадлежит только их художнику.
        if (landOnly && distance >= 0) {
            return SwampPoint.DRY;
        }
        var grain = grains(x, y);
        double edge = strength * 1.42 + .21 * grain.roll() + .11 * grain.rough()
                + .052 * grain.grain() + .075 * grain.broad();
        double weight = clamp((edge - .22) * 1.24 + clamp((distance + 10) / 10)
                * clamp((strength - .18) * 2)) * clamp((3.1 - distance + .92 * grain.rough()) / 3.2);
        if (weight <= 0) {
            return SwampPoint.DRY;
        }
        double pools = pools(x, y, grain, patches, weight, distance);
        double tone = weight * clamp(.53 + .42 * grain.roll() + .17 * grain.broad()
                + .19 * grain.rough() + .12 * grain.grain());
        return new SwampPoint((float) weight, (float) tone, (float) pools);
    }

    private Grain grains(int x, int y) {
        return new Grain(noise.at(x / 3.9, y / 2.4), noise.at(x / 1.3, y / 1.3),
                noise.at(x / 15.0, y / 8.0), noise.at(x / 32.0 + 49, y / 28.0));
    }

    private double pools(int x, int y, Grain grain, List<SwampPatch> patches, double weight, double distance) {
        double xx = x + 2.3 * noise.at(x / 17.0 + 12, y / 12.0) + .6 * grain.rough();
        double yy = y + 1.65 * noise.at(x / 11.0, y / 9.0 + 16) + .37 * grain.grain();
        double z = -1;
        for (var patch : patches) {
            z = Math.max(z, patch.pool(xx, yy));
        }
        double a = z + .32 * grain.rough() + .31 * grain.roll() + .21 * grain.broad() + .12 * grain.grain();
        return clamp((a + .17) * .92) * clamp((weight - .16) * 1.6) * clamp(-distance / 3);
    }

    private static double clamp(double value) {
        return Math.clamp(value, 0, 1);
    }

    private record Grain(double rough, double grain, double roll, double broad) {
    }
}
