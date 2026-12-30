package com.kniazkov.war.ui.map.vector.river;

import java.awt.Color;

/** Канонические краски двух последовательных flush речной кромки. */
enum RiverBankBand {
    SHADOW(1, 0x382c21, .42f, false),
    LIGHT(1, 0xe6ba85, .26f, false),
    OCHRE(1, 0xbd905e, .36f, false),
    FOAM_NEAR(2, 0xf4fffb, .72f, true),
    FOAM_OUTER(2, 0xf4fffb, .49f, true),
    WET_ROCK(2, 0x174b58, .22f, true),
    WET_STREAK(2, 0x254834, .28f, true),
    GRIT_DARK(2, 0x5e4c32, .42f, false),
    GRIT_LIGHT(2, 0xfff4c5, .42f, false),
    REED_DARK(2, 0x385e29, .92f, false),
    REED_LIGHT(2, 0x839b36, .92f, false);

    private final int phase;
    private final Color color;
    private final float opacity;
    private final boolean wet;

    RiverBankBand(int phase, int rgb, float opacity, boolean wet) {
        this.phase = phase;
        color = new Color(rgb);
        this.opacity = opacity;
        this.wet = wet;
    }

    int phase() {
        return phase;
    }

    Color color() {
        return color;
    }

    float opacity() {
        return opacity;
    }

    boolean wet() {
        return wet;
    }
}
