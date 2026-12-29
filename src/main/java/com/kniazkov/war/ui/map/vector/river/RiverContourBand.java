package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.contour.ContourGrid;
import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import com.kniazkov.war.ui.map.vector.contour.ContourSample;
import com.kniazkov.war.ui.map.vector.water.WaterContourBand;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/** Палитра шестидесяти заливок river.html в порядке наложения. */
record RiverContourBand(RiverMaterial material, double level, Color color, float opacity) {
    private static final List<RiverContourBand> BANDS = create();
    private static final List<RiverMaterial> ORDER = BANDS.stream().map(RiverContourBand::material).distinct().toList();

    static List<RiverContourBand> bands() {
        return BANDS;
    }

    static List<RiverMaterial> order() {
        return ORDER;
    }

    ContourGrid grid(ContourRegion region, ContourSample sample) {
        return new ContourGrid(region, sample, 1, level, 0);
    }

    private static List<RiverContourBand> create() {
        var result = new ArrayList<RiverContourBand>(60);
        // Порядок enum нужен численным полям, а не живописи.
        // Тень ущелья и свет ложатся после глубины, но до контактной тени.
        for (var material : List.of(RiverMaterial.BANK, RiverMaterial.SAND, RiverMaterial.CLIFF,
                RiverMaterial.FRINGE, RiverMaterial.DEPTH, RiverMaterial.CAST, RiverMaterial.GLOSS,
                RiverMaterial.SHADE, RiverMaterial.SURF)) {
            if (material == RiverMaterial.CAST) {
                serial(result, material, 8, .108, 0x0d3d42, .125f);
            } else if (material == RiverMaterial.GLOSS) {
                serial(result, material, 5, .16, 0xb0e1d8, .058f);
            } else {
                for (var band : WaterContourBand.bands()) {
                    if (band.material() == material.sea()) {
                        result.add(new RiverContourBand(material, band.level(), band.color(), band.opacity()));
                    }
                }
            }
        }
        return List.copyOf(result);
    }

    private static void serial(List<RiverContourBand> result, RiverMaterial material, int count, double step,
                               int rgb, float opacity) {
        for (int i = 1; i <= count; i++) {
            result.add(new RiverContourBand(material, i * step, new Color(rgb), opacity));
        }
    }
}
