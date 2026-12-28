package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.ui.map.vector.RasterScratch;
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

/** Эллиптическая тень в единой глобальной физической сетке; никакой копии растра дерева. */
final class ForestShadowPaint implements Paint {
    private final ForestShadow shadow;
    private final RasterScratch scratch;

    ForestShadowPaint(ForestShadow shadow, RasterScratch scratch) {
        this.shadow = shadow;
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
        private final double sx;
        private final double sy;
        private final long tx;
        private final long ty;

        Context(AffineTransform transform) {
            sx = transform.getScaleX();
            sy = transform.getScaleY();
            tx = Math.round(transform.getTranslateX());
            ty = Math.round(transform.getTranslateY());
        }

        @Override
        public ColorModel getColorModel() {
            return ColorModel.getRGBdefault();
        }

        @Override
        public Raster getRaster(int x, int y, int width, int height) {
            var raster = scratch.raster(width, height);
            var data = ((DataBufferInt) raster.getDataBuffer()).getData();
            int index = 0;
            for (int row = 0; row < height; row++) {
                double v = (((long) y + row - ty + .5) / sy - shadow.y()) / shadow.ry();
                for (int col = 0; col < width; col++) {
                    double u = (((long) x + col - tx + .5) / sx - shadow.x()) / shadow.rx();
                    data[index++] = ForestShade.pixel(Math.sqrt(u * u + v * v));
                }
            }
            return raster;
        }

        @Override
        public void dispose() {
            // Резерв принадлежит фазе леса и используется следующим эллипсом.
        }
    }
}
