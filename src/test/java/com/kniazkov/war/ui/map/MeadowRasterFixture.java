package com.kniazkov.war.ui.map;

import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

final class MeadowRasterFixture {
    private MeadowRasterFixture() {
    }

    static BufferedImage assemble(PreparedRaster prepared, int column, int row, RasterScale scale) {
        return assemble(prepared, column, row, scale, false);
    }

    static BufferedImage assemble(PreparedRaster prepared, int column, int row, RasterScale scale, boolean reverse) {
        var rasterizer = new BlockRasterizer(prepared.scene(), prepared.painter(), prepared.padding());
        var first = rasterizer.plan(column, row, scale).interior();
        var last = rasterizer.plan(column + 1, row + 1, scale).interior();
        var image = new BufferedImage(last.right() - first.left(), last.bottom() - first.top(),
                BufferedImage.TYPE_INT_ARGB_PRE);
        for (int i = 0; i < 4; i++) {
            int index = reverse ? 3 - i : i;
            var block = rasterizer.rasterize(column + index % 2, row + index / 2, scale);
            image.getRaster().setRect(block.bounds().left() - first.left(), block.bounds().top() - first.top(),
                    block.image().getRaster());
        }
        return image;
    }

    static BufferedImage onePass(PreparedRaster prepared, int column, int row, RasterScale scale) {
        int x = column * 16;
        int y = row * 16;
        int left = scale.edgeX(x);
        int top = scale.edgeY(y);
        int right = scale.edgeX(x + 32);
        int bottom = scale.edgeY(y + 32);
        int marginX = (int) Math.ceil(prepared.padding().cells() * scale.cellWidth()) + prepared.padding().pixels();
        int marginY = (int) Math.ceil(prepared.padding().cells() * scale.cellHeight()) + prepared.padding().pixels();
        var padded = new DeviceBounds(left - marginX, top - marginY, right + marginX, bottom + marginY);
        var image = draw(prepared, scale, padded);
        return image.getSubimage(marginX, marginY, right - left, bottom - top);
    }

    private static BufferedImage draw(PreparedRaster prepared, RasterScale scale, DeviceBounds bounds) {
        var image = new BufferedImage(bounds.width(), bounds.height(), BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.translate(-bounds.left(), -bounds.top());
            g.scale(scale.cellWidth(), scale.cellHeight());
            var area = new WorldBounds(bounds.left() / scale.cellWidth(), bounds.top() / scale.cellHeight(),
                    bounds.right() / scale.cellWidth(), bounds.bottom() / scale.cellHeight());
            prepared.painter().draw(g, prepared.scene().geometry(), area, prepared.scene().query(area));
        } finally {
            g.dispose();
        }
        return image;
    }

    static int[] pixels(BufferedImage image) {
        return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }

    static Difference compare(BufferedImage a, BufferedImage b, int splitX, int splitY) {
        int changed = 0;
        int seam = 0;
        int max = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                int first = a.getRGB(x, y);
                int second = b.getRGB(x, y);
                if (first != second) {
                    changed++;
                    if (Math.abs(x - splitX) <= 3 || Math.abs(y - splitY) <= 3) {
                        seam++;
                    }
                    for (int shift = 0; shift <= 24; shift += 8) {
                        max = Math.max(max, Math.abs((first >>> shift & 255) - (second >>> shift & 255)));
                    }
                }
            }
        }
        return new Difference(changed, seam, max);
    }

    record Difference(int changed, int seam, int max) {
    }
}
