package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.ui.map.vector.contour.ContourGrid;
import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import java.awt.Color;
import java.util.List;

/** Пятнадцать уровней, оттенков и прозрачностей marshes() в исходном порядке. */
record SwampBand(SwampMaterial material, double level, Color color, float opacity) {
    private static final List<SwampBand> BANDS = List.of(
            wet(.09, .034f), wet(.25, .046f), wet(.43, .058f), wet(.64, .07f), wet(.85, .076f),
            tone(.24, .061f), tone(.44, .076f), tone(.62, .09f), tone(.79, .074f),
            pool(.04, 0x254e2f, .3f), pool(.16, 0x245938, .33f), pool(.28, 0x356559, .57f),
            pool(.42, 0x488074, .81f), pool(.62, 0x5a968a, .8f), pool(.82, 0x70a69a, .57f));

    static List<SwampBand> bands() {
        return BANDS;
    }

    ContourGrid grid(ContourRegion region, SwampField field) {
        return new ContourGrid(region, (x, y) -> field.at(material, x, y), 1, level, 0);
    }

    private static SwampBand wet(double level, float opacity) {
        return new SwampBand(SwampMaterial.WET, level, new Color(0x1d6845), opacity);
    }

    private static SwampBand tone(double level, float opacity) {
        return new SwampBand(SwampMaterial.TONE, level, new Color(0x30653e), opacity);
    }

    private static SwampBand pool(double level, int rgb, float opacity) {
        return new SwampBand(SwampMaterial.POOLS, level, new Color(rgb), opacity);
    }
}
