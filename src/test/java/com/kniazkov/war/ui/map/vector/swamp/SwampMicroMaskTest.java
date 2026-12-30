package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGround;
import com.kniazkov.war.ui.map.vector.river.RiverLandscape;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет весь отображённый охват, включая физические пиксели антиалиасинга. */
final class SwampMicroMaskTest {
    @Test
    void noAntialiasedPixelOfGlintsEscapesPoolOrGrassEscapesWetGround() throws IOException {
        var geography = SwampReference.geography(0);
        var landscape = new SwampLandscape(geography, new RiverLandscape(geography));
        var renderer = new SwampMicroRenderer(geography, landscape);
        var area = new WorldBounds(4, 5, 10, 9);
        var field = landscape.region(ShorePlan.forArea(area));
        for (double scale : new double[]{.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2, 3}) {
            for (boolean pool : new boolean[]{true, false}) {
                var image = render(renderer, area, scale, pool);
                assertTrue(changed(image, area, scale, pool, field) > 0,
                        "Нет проверяемых пикселей " + scale + " " + pool);
            }
        }
    }

    private static BufferedImage render(SwampMicroRenderer renderer, WorldBounds area, double scale, boolean pool) {
        int w = (int) Math.floor((area.right() - area.left()) * 36 * scale);
        int h = (int) Math.floor((area.bottom() - area.top()) * 36 * scale);
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            pen.setColor(MeadowGround.BASE);
            pen.fillRect(0, 0, w, h);
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            pen.scale(36 * scale, 36 * scale);
            pen.translate(-area.left(), -area.top());
            renderer.draw(pen, area, pool);
        } finally {
            pen.dispose();
        }
        return image;
    }

    private static long changed(BufferedImage image, WorldBounds area, double scale, boolean pool, SwampField field) {
        long count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) != MeadowGround.BASE.getRGB()) {
                    count++;
                    int px = (int) Math.round(area.left() * 36 + (x + .5) / scale);
                    int py = (int) Math.round(area.top() * 36 + (y + .5) / scale);
                    float value = field.at(pool ? SwampMaterial.POOLS : SwampMaterial.WET, px, py);
                    assertTrue(pool ? value >= .31 : value > 0,
                            "Вне маски " + scale + " " + pool + " " + px + "," + py + "=" + value);
                }
            }
        }
        return count;
    }
}
