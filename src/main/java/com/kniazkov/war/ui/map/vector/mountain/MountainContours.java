package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.RasterScale;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;

/** Рисует ровно одну составную заливку на уровень в исходном порядке. */
final class MountainContours {
    private MountainContours() {
    }

    static void draw(Graphics2D pen, MountainRenderPlan plan, MountainMask mask, MountainContactField contact) {
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / RasterScale.CELL_PIXELS, 1.0 / RasterScale.CELL_PIXELS);
            for (var band : MountainContourBand.bands()) {
                MountainRandom.checkpoint();
                drawBand(local, plan, mask, contact, band);
            }
        } finally {
            local.dispose();
        }
    }

    private static void drawBand(Graphics2D pen, MountainRenderPlan plan, MountainMask mask,
                                 MountainContactField contact, MountainContourBand band) {
        // Составные кольца even-odd: даже если внутренняя и наружная границы
        // попадают в одну клетку, не накладываем alpha повторно. После выхода
        // из метода путь и его индекс не удерживаются следующим уровнем.
        var contour = band.contour(plan, mask, contact);
        if (contour.edges() != 0) {
            pen.setColor(band.color());
            pen.setComposite(AlphaComposite.SrcOver.derive(band.opacity()));
            pen.fill(contour.path());
        }
    }
}
