package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.ui.map.vector.RasterScratch;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import java.awt.Color;
import java.awt.Paint;
import java.awt.PaintContext;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Transparency;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.ColorModel;
import java.awt.image.DataBufferInt;
import java.awt.image.Raster;

/**
 * Мягкий эллиптический градиент в общей физической сетке.
 * Java2D запрашивает маленькие растровые фрагменты краски; каждый пиксель вычисляется
 * независимо от начала фрагмента и сдвига рабочего блока.
 */
final class MeadowGradient implements Paint {
    private final Color tint;
    private final double rx;
    private final double ry;
    private final VectorFigure figure;
    private final RasterScratch scratch;

    MeadowGradient(Color tint, double rx, double ry, VectorFigure figure, RasterScratch scratch) {
        this.tint = tint;
        this.rx = rx * figure.scale();
        this.ry = ry * figure.scale();
        this.figure = figure;
        this.scratch = scratch;
    }

    @Override
    public int getTransparency() {
        return Transparency.TRANSLUCENT;
    }

    @Override
    public PaintContext createContext(ColorModel model, Rectangle device, Rectangle2D user,
                                      AffineTransform transform, RenderingHints hints) {
        return new Context(transform);
    }

    private final class Context implements PaintContext {
        private final ColorModel model = ColorModel.getRGBdefault();
        private final double sx;
        private final double sy;
        private final long tx;
        private final long ty;
        private final double cos = Math.cos(figure.rotation());
        private final double sin = Math.sin(figure.rotation());
        private final int rgb = tint.getRGB() & 0xFFFFFF;

        private Context(AffineTransform transform) {
            sx = transform.getScaleX();
            sy = transform.getScaleY();
            tx = Math.round(transform.getTranslateX());
            ty = Math.round(transform.getTranslateY());
        }

        @Override
        public ColorModel getColorModel() {
            return model;
        }

        @Override
        public Raster getRaster(int x, int y, int width, int height) {
            // Все последовательные заливки одного блока используют один учтённый массив.
            var buffer = scratch.raster(width, height);
            var data = ((DataBufferInt) buffer.getDataBuffer()).getData();
            int index = 0;
            for (int j = 0; j < height; j++) {
                double worldY = ((long) y + j - ty + 0.5) / sy - figure.y();
                for (int i = 0; i < width; i++) {
                    double worldX = ((long) x + i - tx + 0.5) / sx - figure.x();
                    data[index++] = pixel(worldX, worldY);
                }
            }
            return buffer;
        }

        private int pixel(double x, double y) {
            double u = (x * cos + y * sin) / rx;
            double v = (-x * sin + y * cos) / ry;
            double radius = Math.sqrt(u * u + v * v);
            int alpha = (int) Math.round(tint.getAlpha() * Math.max(0, 1 - radius));
            return alpha << 24 | rgb;
        }

        @Override
        public void dispose() {
            // Массив принадлежит одному вызову художника, а не отдельному контексту.
        }
    }
}
