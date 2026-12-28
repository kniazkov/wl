package com.kniazkov.war.ui.map.vector.water;

import java.awt.Color;

/** Канонические составные заливки ветровой ряби и бликов. */
enum WaveBand {
    DARK(0x053e79, .16f, 52),
    LIGHT(0xb5eff5, .23f, 52),
    GLINT(0xdefaff, .44f, 52),
    ECHO(0xbff2f8, .33f, 52),
    CLUSTER_HEAD(0xf2ffff, .73f, 3),
    CLUSTER_TAIL(0xf2ffff, .42f, 18);

    private final Color color;
    private final float opacity;
    private final int maximum;

    WaveBand(int rgb, float opacity, int maximum) {
        color = new Color(rgb);
        this.opacity = opacity;
        this.maximum = maximum;
    }

    Color color() {
        return color;
    }

    float opacity() {
        return opacity;
    }

    int maximum() {
        return maximum;
    }
}
