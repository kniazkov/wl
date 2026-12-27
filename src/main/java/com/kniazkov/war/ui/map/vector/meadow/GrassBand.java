package com.kniazkov.war.ui.map.vector.meadow;

import java.awt.Color;

/** Шесть неброских полос травы из утверждённого meadow.html, в порядке наложения. */
enum GrassBand {
    DARK(0x265B36, 41, 1),
    GREEN(0x4F7935, 41, 1),
    LIGHT(0xB7D87A, 41, 1),
    LIME(0xCBE572, 41, 1),
    PALE(0xC5E59B, 51, 0.58),
    DEEP(0x286638, 51, 0.58);

    private final Color color;
    private final double length;

    GrassBand(int rgb, int alpha, double length) {
        color = new Color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, alpha);
        this.length = length;
    }

    Color color() {
        return color;
    }

    double length() {
        return length;
    }
}
