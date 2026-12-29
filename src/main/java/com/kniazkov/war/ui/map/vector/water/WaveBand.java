package com.kniazkov.war.ui.map.vector.water;

import java.awt.Color;

/** Канонические составные заливки ветровой ряби и бликов. */
public enum WaveBand {
    /** Тёмный гребень. */
    DARK(0x053e79, .16f, 52),
    /** Светлый гребень. */
    LIGHT(0xb5eff5, .23f, 52),
    /** Яркий блик. */
    GLINT(0xdefaff, .44f, 52),
    /** Соседний блик. */
    ECHO(0xbff2f8, .33f, 52),
    /** Начальный блик группы. */
    CLUSTER_HEAD(0xf2ffff, .73f, 3),
    /** Остальные блики группы. */
    CLUSTER_TAIL(0xf2ffff, .42f, 18);

    private final Color color;
    private final float opacity;
    private final int maximum;

    WaveBand(int rgb, float opacity, int maximum) {
        color = new Color(rgb);
        this.opacity = opacity;
        this.maximum = maximum;
    }

    /** {@return цвет заливки} */
    public Color color() {
        return color;
    }

    /** {@return прозрачность заливки} */
    public float opacity() {
        return opacity;
    }

    /** {@return верхняя граница числа фигур одного владельца} */
    public int maximum() {
        return maximum;
    }
}
