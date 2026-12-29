package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.contour.ContourGrid;
import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import com.kniazkov.war.ui.map.vector.contour.ContourSample;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * Один из 47 последовательных уровней утверждённой береговой палитры.
 * Общие с рекой цвета и пороги хранятся только здесь.
 * @param material численный материал
 * @param level порог контура
 * @param color цвет заливки
 * @param opacity прозрачность заливки
 */
public record WaterContourBand(ShoreMaterial material, double level, Color color, float opacity) {
    private static final List<WaterContourBand> BANDS = create();

    /** {@return неизменяемый порядок заливок открытой воды} */
    public static List<WaterContourBand> bands() {
        return BANDS;
    }

    ContourGrid grid(ContourRegion region, ContourSample sample) {
        // Все семь исходных полей имеют положительные пороги и нулевую
        // внешнюю рамку, даже у непрозрачной основы воды depth=.001.
        return new ContourGrid(region, sample, 1, level, 0);
    }

    private static List<WaterContourBand> create() {
        var bands = new ArrayList<WaterContourBand>(47);
        bank(bands);
        dryLand(bands);
        depth(bands);
        for (int i = 1; i <= 6; i++) {
            add(bands, ShoreMaterial.SHADE, i * .14, 0x0c4145, .22f);
        }
        add(bands, ShoreMaterial.SURF, .15, 0xd5f9eb, .33f);
        add(bands, ShoreMaterial.SURF, .47, 0xfffbe5, .56f);
        add(bands, ShoreMaterial.SURF, .77, 0xffffff, .77f);
        return List.copyOf(bands);
    }

    private static void bank(List<WaterContourBand> bands) {
        var material = ShoreMaterial.BANK;
        add(bands, material, .01, 0x545326, .36f);
        add(bands, material, .13, 0x877238, .72f);
        add(bands, material, .26, 0x685236, .9f);
        add(bands, material, .53, 0x937044, 1);
        add(bands, material, .74, 0xba9358, 1);
        add(bands, material, .89, 0xbda16c, 1);
    }

    private static void dryLand(List<WaterContourBand> bands) {
        var sand = ShoreMaterial.SAND;
        add(bands, sand, .14, 0xdfbc70, .72f);
        add(bands, sand, .24, 0xf1d28b, .86f);
        add(bands, sand, .39, 0xf5da9c, .68f);
        add(bands, sand, .71, 0xf2ca83, .83f);
        add(bands, sand, .87, 0xc5aa74, .55f);
        var cliff = ShoreMaterial.CLIFF;
        add(bands, cliff, .08, 0x434738, .74f);
        add(bands, cliff, .24, 0x777565, .8f);
        add(bands, cliff, .46, 0x565653, .87f);
        add(bands, cliff, .68, 0x41474a, .94f);
        var fringe = ShoreMaterial.FRINGE;
        add(bands, fringe, .07, 0x535821, .58f);
        add(bands, fringe, .21, 0x4a5524, .86f);
        add(bands, fringe, .42, 0x453b24, .8f);
        add(bands, fringe, .69, 0x686138, .95f);
    }

    private static void depth(List<WaterContourBand> bands) {
        var material = ShoreMaterial.DEPTH;
        add(bands, material, .001, 0x92dfcd, 1);
        add(bands, material, 2, 0x55d6c9, .52f);
        add(bands, material, 4, 0x2ec7cb, .48f);
        add(bands, material, 7, 0x20c3cc, .39f);
        add(bands, material, 10, 0x1bb7cf, .38f);
        add(bands, material, 14, 0x16a6d1, .35f);
        add(bands, material, 18, 0x1399d3, .32f);
        add(bands, material, 22, 0x108bc9, .33f);
        add(bands, material, 27, 0x1282cb, .31f);
        add(bands, material, 32, 0x1c7ecd, .3f);
        add(bands, material, 39, 0x1777c1, .32f);
        add(bands, material, 46, 0x186bbd, .3f);
        add(bands, material, 54, 0x1562ae, .28f);
        add(bands, material, 64, 0x1258ae, .29f);
        add(bands, material, 75, 0x184fa0, .27f);
        add(bands, material, 89, 0x13469c, .26f);
        add(bands, material, 108, 0x164798, .36f);
        add(bands, material, 129, 0x133f91, .35f);
        add(bands, material, 156, 0x143d83, .27f);
    }

    private static void add(List<WaterContourBand> bands, ShoreMaterial material, double threshold,
                            int rgb, float opacity) {
        bands.add(new WaterContourBand(material, threshold, new Color(rgb), opacity));
    }
}
