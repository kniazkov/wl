package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.RoadLine;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.Comparator;

/** Локальный индекс только фактических отрезков дороги, с однозначным выбором ближайшей точки. */
public final class MountainRoads {
    /** Конечный радиус влияния дороги на высоту переднего склона в макете. */
    public static final double RANGE = 73;
    private static final int CELL = RasterScale.CELL_PIXELS;
    private static final Comparator<Line> ORDER = Comparator.comparing(Line::from, Cell.ROW_ORDER)
            .thenComparing(Line::to, Cell.ROW_ORDER);
    private final int size;
    private final Line[] lines;
    private final int[] offsets;

    /**
     * Сохраняет неизменяемые координаты существующих отрезков, не дополняя сеть.
     * @param geometry география мира
     * @param roads реальные отрезки общего художника
     */
    public MountainRoads(LandscapeGeometry geometry, List<? extends RoadLine> roads) {
        size = geometry.size();
        var sorted = new TreeSet<>(ORDER);
        for (var road : roads) {
            MountainRandom.checkpoint();
            var line = Line.copy(road);
            if (!valid(geometry, line)) {
                throw new IllegalArgumentException("Отрезок не соответствует исходной дороге");
            }
            sorted.add(line);
        }
        lines = sorted.toArray(Line[]::new);
        offsets = offsets();
    }

    private static boolean valid(LandscapeGeometry geometry, Line line) {
        var a = line.from();
        var b = line.to();
        return geometry.contains(a) && geometry.contains(b) && geometry.hasRoad(a) && geometry.hasRoad(b)
                && Math.abs(a.x() - b.x()) <= 1 && Math.abs(a.y() - b.y()) <= 1;
    }

    private int[] offsets() {
        var result = new int[size * size + 1];
        for (var line : lines) {
            result[line.from().y() * size + line.from().x() + 1]++;
        }
        for (int i = 1; i < result.length; i++) {
            result[i] += result[i - 1];
        }
        return result;
    }

    /**
     * Ближайшая точка фактической полилинии. При равенстве расстояний
     * остаётся канонически первый отрезок (сначала строка, затем колонка обоих концов).
     * @param x мировая абсцисса, логические пиксели
     * @param y мировая ордината, логические пиксели
     * @return точка в конечном радиусе либо пустой результат
     */
    public Optional<Nearest> nearest(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("Неконечная координата дороги");
        }
        var best = new NearestSearch(x, y);
        // Отрезок не длиннее одной клетки по каждой оси. Поэтому начало
        // может лежать ещё на клетку дальше ближайшей точки.
        int left = lower(x);
        int right = upper(x);
        for (int row = lower(y); row < upper(y); row++) {
            for (int index = offsets[row * size + left]; index < offsets[row * size + right]; index++) {
                best.consider(lines[index]);
            }
        }
        return Optional.ofNullable(best.nearest());
    }

    private int lower(double coordinate) {
        return Math.clamp((int) Math.floor((coordinate - RANGE - CELL) / CELL), 0, size);
    }

    private int upper(double coordinate) {
        return Math.clamp((int) Math.ceil((coordinate + RANGE + CELL) / CELL), 0, size);
    }

    /** {@return число исходных отрезков без повторений} */
    public int count() {
        return lines.length;
    }

    /** {@return полезная нагрузка индекса, не считая заголовков и ссылок JVM} */
    public long payloadBytes() {
        return 4L * offsets.length + 4L * Integer.BYTES * lines.length;
    }

    /** Точка на фактическом отрезке и квадрат расстояния в логических пикселях.
     * @param x абсцисса
     * @param y ордината
     * @param squaredDistance квадрат расстояния
     */
    public record Nearest(double x, double y, double squaredDistance) {
    }

    private record Line(Cell from, Cell to) implements RoadLine {
        static Line copy(RoadLine source) {
            var a = source.from();
            var b = source.to();
            return Cell.ROW_ORDER.compare(a, b) <= 0 ? new Line(a, b) : new Line(b, a);
        }
    }

    private static final class NearestSearch {
        private final double x;
        private final double y;
        private Nearest nearest;

        NearestSearch(double x, double y) {
            this.x = x;
            this.y = y;
        }

        void consider(Line line) {
            double x0 = line.from().x() * CELL + CELL / 2.0;
            double y0 = line.from().y() * CELL + CELL / 2.0;
            double dx = (line.to().x() - line.from().x()) * CELL;
            double dy = (line.to().y() - line.from().y()) * CELL;
            double squared = dx * dx + dy * dy;
            double t = squared == 0 ? 0 : Math.clamp(((x - x0) * dx + (y - y0) * dy) / squared, 0, 1);
            double px = x0 + dx * t;
            double py = y0 + dy * t;
            double distance = (x - px) * (x - px) + (y - py) * (y - py);
            if (distance <= RANGE * RANGE && (nearest == null || distance < nearest.squaredDistance())) {
                nearest = new Nearest(px, py, distance);
            }
        }

        Nearest nearest() {
            return nearest;
        }
    }
}
