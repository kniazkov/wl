package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.function.BiConsumer;

/** Одинаковое мировое перо для отдельных фаз и объединённого фасада. */
final class RiverLandscapeRaster {
    static final int GROUND = 0xff70a649;
    static final double[] SCALES = {.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2};

    private RiverLandscapeRaster() {
    }

    static BufferedImage render(Rectangle bounds, double scale, BiConsumer<Graphics2D, WorldBounds> draw) {
        var image = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            pen.setColor(new Color(GROUND));
            pen.fillRect(0, 0, bounds.width, bounds.height);
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            pen.translate(-bounds.x, -bounds.y);
            double cells = RasterScale.CELL_PIXELS * scale;
            pen.scale(cells, cells);
            double margin = Math.ceil(12 / scale) / RasterScale.CELL_PIXELS;
            draw.accept(pen, new WorldBounds(bounds.x / cells - margin, bounds.y / cells - margin,
                    (bounds.x + bounds.width) / cells + margin, (bounds.y + bounds.height) / cells + margin));
        } finally {
            pen.dispose();
        }
        return image;
    }

    static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    static int[] crop(BufferedImage image, Rectangle area, Rectangle whole) {
        return pixels(image.getSubimage(area.x - whole.x, area.y - whole.y, area.width, area.height));
    }
}
