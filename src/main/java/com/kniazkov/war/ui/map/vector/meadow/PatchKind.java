package com.kniazkov.war.ui.map.vector.meadow;

import java.awt.Color;

/** Сначала два размера мягких пятен, затем четыре группы прозрачных неровных контуров. */
enum PatchKind {
    LARGE,
    RADIAL,
    IRREGULAR;

    private static final int[] RADIAL_COLORS = {0xACCC58, 0x31784B, 0x569240, 0xACCA54};
    private static final int[] MID_COLORS = {0xBADB65, 0x286540, 0xC4D151, 0x407B39};

    int count(MeadowRandom random) {
        double chance = random.next();
        // Внутри исходных 160 клеток 22 крупных, 48 меньших и 172 неровных центра.
        return switch (this) {
            case LARGE -> chance < 0.1375 ? 1 : 0;
            case RADIAL -> chance < 0.30 ? 1 : 0;
            case IRREGULAR -> irregularCount(chance);
        };
    }

    private static int irregularCount(double chance) {
        return chance < 0.34 ? 0 : chance < 0.71 ? 1 : chance < 0.91 ? 2 : chance < 0.98 ? 3 : 4;
    }

    double radiusX(MeadowRandom random) {
        return switch (this) {
            case LARGE -> random.between(68, 132) / 36;
            case RADIAL -> random.between(16, 64) / 36;
            case IRREGULAR -> random.between(5, 40) / 36;
        };
    }

    double radiusY(MeadowRandom random) {
        return switch (this) {
            case LARGE -> random.between(36, 94) / 36;
            case RADIAL -> random.between(12, 55) / 36;
            case IRREGULAR -> random.between(3, 32) / 36;
        };
    }

    Color color(int index) {
        int rgb = (this == IRREGULAR ? MID_COLORS : RADIAL_COLORS)[index];
        int alpha = switch (this) {
            case LARGE -> 102;
            case RADIAL -> 51;
            case IRREGULAR -> 18;
        };
        return new Color(rgb | alpha << 24, true);
    }
}
