package com.kniazkov.war.ui.map.vector.water;

import java.awt.Color;

/** Канонический порядок восьми составных красок второго цикла берега. */
enum MicroDetailBand {
    FOAM_NEAR(0xf4fffb, .72f, ShoreField.Side.WATER),
    FOAM_OUTER(0xf4fffb, .49f, ShoreField.Side.WATER),
    WET_ROCK(0x174b58, .22f, ShoreField.Side.WATER),
    WET_STREAK(0x254834, .28f, ShoreField.Side.WATER),
    GRIT_DARK(0x5e4c32, .42f, ShoreField.Side.LAND),
    GRIT_LIGHT(0xfff4c5, .42f, ShoreField.Side.LAND),
    REED_DARK(0x385e29, .92f, ShoreField.Side.LAND),
    REED_LIGHT(0x839b36, .92f, ShoreField.Side.LAND);

    private final Color color;
    private final float opacity;
    private final ShoreField.Side side;

    MicroDetailBand(int rgb, float opacity, ShoreField.Side side) {
        color = new Color(rgb);
        this.opacity = opacity;
        this.side = side;
    }

    Color color() {
        return color;
    }

    float opacity() {
        return opacity;
    }

    ShoreField.Side side() {
        return side;
    }
}
