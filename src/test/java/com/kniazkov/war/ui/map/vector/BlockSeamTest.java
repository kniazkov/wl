package com.kniazkov.war.ui.map.vector;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Попиксельная проверка стыка, а не только размеров буферов. */
final class BlockSeamTest {
    @Test
    void fourBlocksMatchOnePassAtAllSupportedScalesInEitherOrderAndAtPixelOffset() {
        var scene = RasterFixture.scene(64);
        var rasterizer = new BlockRasterizer(scene, RasterFixture::draw, RasterPadding.DEFAULT);
        var unclipped = new BlockRasterizer(scene, RasterFixture::draw, new RasterPadding(8, 4));
        for (double factor : List.of(1.0, 1.25, 1.5, 1.75, 2.0, 1.2349)) {
            var scale = new RasterScale(factor, factor);
            var expected = RasterFixture.reference(scene, scale);
            var blocks = blocks(rasterizer, scale);
            var image = assemble(blocks, scale, 0);
            assertSeam(expected, image, scale, 0);
            assertSeam(expected, assemble(blocks.reversed(), scale, 1), scale, 1);
            var repeated = blocks(rasterizer, scale);
            assertSeam(expected, assemble(repeated.reversed(), scale, 0), scale, 0);
            // Большой запас этой контрольной сцены охватывает кривую целиком;
            // отличие покрытия отдельных пикселей на её краю исчезает.
            assertEquals(0, difference(expected, assemble(blocks(unclipped, scale), scale, 0),
                    scale, 0, false).maximum());
        }
    }

    @Test
    void missingOrDoubleTranslucentShadowCannotPassSeamComparison() {
        var scene = RasterFixture.scene(64);
        var scale = new RasterScale(1.25, 1.25);
        var expected = RasterFixture.reference(scene, scale);
        var good = new BlockRasterizer(scene, RasterFixture::draw, RasterPadding.DEFAULT);
        var missing = new BlockRasterizer(scene, (g, geo, area, figures) -> RasterFixture.draw(g, geo, area,
                figures.stream().filter(figure -> figure.sample() != RasterFixture.SHADOW).toList()),
                RasterPadding.DEFAULT);
        var doubled = new BlockRasterizer(scene, (g, geo, area, figures) -> {
            var more = new ArrayList<VectorFigure>();
            for (var figure : figures) {
                more.add(figure);
                if (figure.sample() == RasterFixture.SHADOW) {
                    more.add(figure);
                }
            }
            RasterFixture.draw(g, geo, area, more);
        }, RasterPadding.DEFAULT);
        var absent = new ArrayList<>(blocks(good, scale));
        absent.set(3, missing.rasterize(1, 1, scale));
        var doublePaint = new ArrayList<>(blocks(good, scale));
        doublePaint.set(3, doubled.rasterize(1, 1, scale));
        assertTrue(difference(expected, assemble(absent, scale, 0), scale, 0, true).maximum() > 5);
        assertTrue(difference(expected, assemble(doublePaint, scale, 0), scale, 0, true).maximum() > 5);
    }

    private static List<RasterBlock> blocks(BlockRasterizer rasterizer, RasterScale scale) {
        return List.of(rasterizer.rasterize(0, 0, scale), rasterizer.rasterize(1, 0, scale),
                rasterizer.rasterize(0, 1, scale), rasterizer.rasterize(1, 1, scale));
    }

    private static BufferedImage assemble(List<RasterBlock> blocks, RasterScale scale, int offset) {
        var image = new BufferedImage(scale.edgeX(32) + offset, scale.edgeY(32) + offset,
                BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            // Обе дробные физические координаты округляются к одному сдвигу
            // общей сетки; эталон не повторяет округление каждого блока.
            g.translate(offset == 0 ? 0 : offset + 0.37, offset == 0 ? 0 : offset - 0.22);
            g.scale(scale.x(), scale.y());
            for (var block : blocks) {
                block.draw(g);
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    private static void assertSeam(BufferedImage expected, BufferedImage actual, RasterScale scale, int offset) {
        assertEquals(0, difference(expected, actual, scale, offset, true).maximum(),
                "Шов: " + scale + " / " + offset);
        var frame = difference(expected, actual, scale, offset, false);
        // Marlin меняет дискретизацию кривой при отсечении далёкого участка.
        // Допуск только для редких пикселей вне шва (максимум 16/255, не более 0,05 %).
        assertTrue(frame.maximum() <= 16 && frame.changed() <= (long) expected.getWidth() * expected.getHeight()
                / 2000, "Сглаживание кадра " + scale + ": " + frame);
    }

    /** Наибольшая разница канала; полосы шва проверяются отдельно от всей области. */
    private static Difference difference(BufferedImage expected, BufferedImage actual, RasterScale scale,
                                  int offset, boolean seam) {
        int max = 0;
        long changed = 0;
        for (int y = 0; y < expected.getHeight(); y++) {
            for (int x = 0; x < expected.getWidth(); x++) {
                if (!seam || Math.abs(x - scale.edgeX(16)) <= 3 || Math.abs(y - scale.edgeY(16)) <= 3) {
                    int delta = channelDifference(expected.getRGB(x, y), actual.getRGB(x + offset, y + offset));
                    max = Math.max(max, delta);
                    changed += delta == 0 ? 0 : 1;
                }
            }
        }
        return new Difference(max, changed);
    }

    private record Difference(int maximum, long changed) {
    }

    private static int channelDifference(int a, int b) {
        int max = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            max = Math.max(max, Math.abs((a >>> shift & 255) - (b >>> shift & 255)));
        }
        return max;
    }
}
