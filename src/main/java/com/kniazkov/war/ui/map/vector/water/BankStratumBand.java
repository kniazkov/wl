package com.kniazkov.war.ui.map.vector.water;

import java.awt.Color;

/** Три последовательные краски оголённых слоёв земли в исходном макете. */
enum BankStratumBand {
    SHADOW(0x382c21, .42f),
    LIGHT(0xe6ba85, .26f),
    OCHRE(0xbd905e, .36f);

    private final Color color;
    private final float opacity;

    BankStratumBand(int rgb, float opacity) {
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
