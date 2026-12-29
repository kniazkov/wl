package com.kniazkov.war.ui.map.vector.river;

import java.awt.Color;

/** Три составные краски отдельного продольного flush. */
enum RiverStreakBand {
    DARK(0x084e75, .22f),
    LIGHT(0xebfff9, .19f),
    RAPIDS(0xebfff9, .50f);

    private final Color color;
    private final float opacity;

    RiverStreakBand(int rgb, float opacity) {
        color = new Color(rgb);
        this.opacity = opacity;
    }

    Color color() {
        return color;
    }

    float opacity() {
        return opacity;
    }
}
