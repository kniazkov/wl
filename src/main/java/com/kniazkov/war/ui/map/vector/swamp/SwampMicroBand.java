package com.kniazkov.war.ui.map.vector.swamp;

import java.awt.Color;

/** Четыре составные заливки marshes() в исходном порядке. */
enum SwampMicroBand {
    GLINT(0xcae9da, .73f, true),
    REFLECTION(0x225b44, .57f, true),
    GRASS(0x235930, .44f, false),
    TIPS(0xa4cb5a, .48f, false);

    private final Color color;
    private final float opacity;
    private final boolean pool;

    SwampMicroBand(int rgb, float opacity, boolean pool) {
        color = new Color(rgb);
        this.opacity = opacity;
        this.pool = pool;
    }

    Color color() {
        return color;
    }

    float opacity() {
        return opacity;
    }

    boolean pool() {
        return pool;
    }
}
