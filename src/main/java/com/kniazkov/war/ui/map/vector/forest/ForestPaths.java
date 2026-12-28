package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.RasterScratch;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.List;

/** Один локальный путь на общей физической субпиксельной сетке и представление общего массива. */
final class ForestPaths implements AutoCloseable {
    // Наибольшая составная заливка — восемь четырёхугольников бликов:
    // 8*(MOVE+3*LINE+CLOSE)=40. Образцы галереи не содержат кривых.
    private static final int SEGMENTS = 40;
    private static final double GRID = 256;
    private final Graphics2D pen;
    private final BufferedImage buffer;
    private final Graphics2D source;
    private final int[] data;
    private final Path2D.Double path = new Path2D.Double(Path2D.WIND_NON_ZERO, SEGMENTS);
    private final double[] coords = new double[6];
    private final AffineTransform origin = new AffineTransform();
    private final double sx;
    private final double sy;
    private final long tx;
    private final long ty;
    private final WorldBounds area;
    private double x;
    private double y;
    private double scale;
    private double cos;
    private double sin;
    private double minX;
    private double minY;
    private double maxX;
    private double maxY;

    ForestPaths(Graphics2D device, AffineTransform world, RasterScratch scratch,
                WorldBounds area, List<VectorFigure> figures) {
        pen = device;
        this.area = area;
        sx = world.getScaleX();
        sy = world.getScaleY();
        tx = Math.round(world.getTranslateX());
        ty = Math.round(world.getTranslateY());
        // Художник блока передаёт прямое мировое преобразование с целым физическим сдвигом.
        if (world.getShearX() != 0 || world.getShearY() != 0 || sx <= 0 || sy <= 0
                || tx != world.getTranslateX() || ty != world.getTranslateY()) {
            throw new IllegalArgumentException("Неверная мировая физическая сетка леса");
        }
        var size = capacity(figures);
        // Единственный физический массив уже использовался градиентами.
        // Представление рисует ОДНУ заливку, не растровую копию дерева.
        buffer = new BufferedImage(ColorModel.getRGBdefault(),
                scratch.raster(size.width(), size.height()), false, null);
        data = ((DataBufferInt) buffer.getRaster().getDataBuffer()).getData();
        source = buffer.createGraphics();
        source.setRenderingHints(pen.getRenderingHints());
        pen.setTransform(new AffineTransform());
    }

    static long scratchBytes() {
        return SEGMENTS + 2L * SEGMENTS * Double.BYTES + 6L * Double.BYTES;
    }

    private Size capacity(List<VectorFigure> figures) {
        int width = 1;
        int height = 1;
        for (var figure : figures) {
            if (figure.layer() == FigureLayer.FOREST) {
                var b = figure.bounds();
                // Полный охват уже содержит крону, тень и AA. Дополнительные
                // четыре px покрывают округление наружу и запас пути.
                width = Math.max(width, (int) Math.ceil((b.right() - b.left()) * sx) + 4);
                height = Math.max(height, (int) Math.ceil((b.bottom() - b.top()) * sy) + 4);
            }
        }
        return new Size(width, height);
    }

    void tree(VectorFigure figure) {
        x = figure.x();
        y = figure.y();
        scale = figure.scale() / RasterScale.CELL_PIXELS;
        cos = Math.cos(figure.rotation());
        sin = Math.sin(figure.rotation());
    }

    void draw(TreePart part) {
        path.reset();
        minX = Double.POSITIVE_INFINITY;
        minY = Double.POSITIVE_INFINITY;
        maxX = Double.NEGATIVE_INFINITY;
        maxY = Double.NEGATIVE_INFINITY;
        var iterator = part.points();
        int count = 0;
        while (!iterator.isDone()) {
            if (++count > SEGMENTS) {
                throw new IllegalStateException("Образец превышает доказанный запас пути леса");
            }
            append(iterator.currentSegment(coords));
            iterator.next();
        }
        fill(part);
    }

    private void append(int type) {
        if (type == PathIterator.SEG_CLOSE) {
            path.closePath();
            return;
        }
        double localX = coords[0] * cos - coords[1] * sin;
        double localY = coords[0] * sin + coords[1] * cos;
        // Округление единожды в глобальной сетке, без сдвига блока.
        // 1/256 px точно представимы и при максимальной координате карты.
        double px = snap(sx * (x + localX * scale));
        double py = snap(sy * (y + localY * scale));
        minX = Math.min(minX, px);
        minY = Math.min(minY, py);
        maxX = Math.max(maxX, px);
        maxY = Math.max(maxY, py);
        if (type == PathIterator.SEG_MOVETO) {
            path.moveTo(px, py);
        } else if (type == PathIterator.SEG_LINETO) {
            path.lineTo(px, py);
        } else {
            throw new IllegalStateException("Неожиданная кривая в образце дерева");
        }
    }

    private void fill(TreePart part) {
        int left = (int) Math.floor(minX) - 1;
        int top = (int) Math.floor(minY) - 1;
        int right = (int) Math.ceil(maxX) + 1;
        int bottom = (int) Math.ceil(maxY) + 1;
        if (right <= area.left() * sx || left >= area.right() * sx
                || bottom <= area.top() * sy || top >= area.bottom() * sy) {
            return;
        }
        int width = right - left;
        int height = bottom - top;
        if (width > buffer.getWidth() || height > buffer.getHeight()) {
            throw new IllegalStateException("Заливка выходит за полный охват дерева");
        }
        // Marlin вычисляет пересечения рёбер в float: даже целый сдвиг
        // соседнего блока иногда менял итог на единицу. Здесь начало координат
        // определяется самой заливкой; её маленький растр неизменно одинаков.
        // Очищаем только переносимый прямоугольник того же backing-массива.
        // getData() отключает отслеживание содержимого Java2D; внешний кэш
        // изображения не используется. Перо всегда остаётся в SRC_OVER.
        for (int row = 0; row < height; row++) {
            int offset = row * buffer.getWidth();
            Arrays.fill(data, offset, offset + width, 0);
        }
        origin.setToTranslation(-left, -top);
        source.setTransform(origin);
        source.setColor(part.color());
        source.fill(path);
        int dx = Math.toIntExact(left + tx);
        int dy = Math.toIntExact(top + ty);
        pen.drawImage(buffer, dx, dy, dx + width, dy + height, 0, 0, width, height, null);
    }

    private static double snap(double value) {
        return Math.round(value * GRID) / GRID;
    }

    @Override
    public void close() {
        source.dispose();
    }

    private record Size(int width, int height) {
    }
}
