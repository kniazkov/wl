package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.contour.Contour;
import com.kniazkov.war.ui.map.vector.contour.ContourGrid;
import com.kniazkov.war.ui.map.vector.contour.ContourSample;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/** Один из 24 упорядоченных слоёв утверждённой горной палитры. */
record MountainContourBand(Field field, double level, Color color, float opacity) {
    private static final List<MountainContourBand> BANDS = create();

    static List<MountainContourBand> bands() {
        return BANDS;
    }

    private static List<MountainContourBand> create() {
        var result = new ArrayList<MountainContourBand>(24);
        for (int j = 1; j < 7; j++) {
            result.add(new MountainContourBand(Field.SHADOW, j * .12, new Color(0x1b2b23), .11f));
        }
        for (int j = 1; j < 6; j++) {
            result.add(new MountainContourBand(Field.TOE, j * .15, new Color(0x716b54), .21f));
        }
        result.add(new MountainContourBand(Field.BASE, .65, new Color(0x535341), .8f));
        result.add(new MountainContourBand(Field.BASE, 1, new Color(0x343942), 1));
        int[] colors = {0x43464e, 0x50545c, 0x61636a, 0x707276, 0x828080, 0x93908a,
            0xa4a199, 0xb7b2a6, 0xccc6b6, 0xddd8c8, 0xe3dfd0};
        for (int i = 0; i < colors.length; i++) {
            result.add(new MountainContourBand(Field.TONE, .10 + i * .085, new Color(colors[i]), 1));
        }
        return List.copyOf(result);
    }

    Contour.Result contour(MountainRenderPlan plan, MountainMask mask, MountainContactField contact) {
        // Только base имеет внешнее значение -50 в исходном макете; для
        // остальных полей внешняя рамка равна нулю, включая верхний край мира.
        return Contour.trace(new ContourGrid(plan.region(), field.sample(mask, contact), 1, level, field.exterior()));
    }

    enum Field {
        SHADOW, TOE, BASE, TONE;

        ContourSample sample(MountainMask mask, MountainContactField contact) {
            return switch (this) {
                case SHADOW -> contact::shadow;
                case TOE -> contact::toe;
                case BASE -> mask::base;
                case TONE -> mask::tone;
            };
        }

        double exterior() {
            return this == BASE ? -50 : 0;
        }
    }
}
