package com.kniazkov.war.ui.map.vector.contour;

import java.awt.geom.Path2D;
import java.util.Objects;

/** Неявный граф пересечений одной изолинии с глобальной логической сеткой. */
public final class ContourGrid {
    private final ContourSample sample;
    private final ContourRegion region;
    private final int direction;
    private final double level;
    private final double frame;

    /**
     * Задаёт подписанный уровень: direction * value - level. Внешняя рамка
     * должна оставаться снаружи (неположительный знак), чтобы кольца были замкнуты.
     * @param region ограниченная область
     * @param sample неизменяемое поле
     * @param direction +1 либо -1
     * @param level конечный порог
     * @param exterior исходное скалярное значение на искусственной внешней рамке
     */
    public ContourGrid(ContourRegion region, ContourSample sample, int direction, double level, double exterior) {
        if (direction != 1 && direction != -1 || !Double.isFinite(level) || !Double.isFinite(exterior)
                || exterior * direction - level > 0 || !Double.isFinite(exterior * direction - level)) {
            throw new IllegalArgumentException("Недопустимый уровень или рамка изолинии");
        }
        this.region = Objects.requireNonNull(region, "region");
        this.sample = Objects.requireNonNull(sample, "sample");
        this.direction = direction;
        this.level = level;
        frame = exterior * direction - level;
    }

    private ContourGrid(ContourGrid source, ContourRegion region) {
        sample = source.sample;
        this.region = region;
        direction = source.direction;
        level = source.level;
        frame = source.frame;
    }

    ContourRegion region() {
        return region;
    }

    ContourGrid strip(ContourRegion part) {
        // Полоса меняет только внешнюю рамку: знак и исходный порог
        // уже вычислены, повторное округление frame недопустимо.
        return new ContourGrid(this, part);
    }

    int width() {
        return region.width();
    }

    int height() {
        return region.height();
    }

    int edgeCapacity() {
        return region.edgeCapacity();
    }

    private double value(int x, int y) {
        // Внешняя рамка закрывает контуры за рабочим ореолом, не изменяя
        // исходное поле. У светотени это ноль, у веса горной породы -50.
        if (x == 0 || y == 0 || x == width() - 1 || y == height() - 1) {
            return frame;
        }
        return sample.value(region.left() + x, region.top() + y) * direction - level;
    }

    /**
     * Маска пересечённых сторон клетки (верх, право, низ, лево).
     * @param x локальная колонка клетки
     * @param y локальная строка клетки
     * @return четырёхбитная маска
     */
    public int crossings(int x, int y) {
        int mask = (value(x, y) > 0 ? 1 : 0) | (value(x + 1, y) > 0 ? 2 : 0)
                | (value(x + 1, y + 1) > 0 ? 4 : 0) | (value(x, y + 1) > 0 ? 8 : 0);
        // У ребра i разные знаки углов i и i+1 (верх, право, низ, лево).
        return (mask ^ (mask >>> 1 | mask << 3)) & 15;
    }

    /**
     * Вторая сторона пересечения в той же клетке с исходным правилом седловины.
     * @param x локальная колонка клетки
     * @param y локальная строка клетки
     * @param side пересечённая сторона
     * @return номер парной стороны
     */
    public int paired(int x, int y, int side) {
        int crossed = crossings(x, y);
        if (crossed == 15) {
            // В седле точно тот же asymptotic decider, что в утверждённом contour().
            boolean alternate = value(x, y) * value(x + 1, y + 1) < value(x + 1, y) * value(x, y + 1);
            return alternate ? 3 - side : side ^ 1;
        }
        return Integer.numberOfTrailingZeros(crossed & ~(1 << side));
    }

    int edge(int x, int y, int side) {
        int node = y * width() + x;
        return switch (side) {
            case 0 -> node * 2;
            case 1 -> (node + 1) * 2 + 1;
            case 2 -> (node + width()) * 2;
            case 3 -> node * 2 + 1;
            default -> throw new IllegalArgumentException("Недопустимая сторона узла");
        };
    }

    void point(Path2D.Float path, int edge, boolean first) {
        int node = edge / 2;
        int x = node % width();
        int y = node / width();
        boolean vertical = (edge & 1) != 0;
        double a = value(x, y);
        double b = vertical ? value(x, y + 1) : value(x + 1, y);
        double fraction = a / (a - b);
        // Округление до десятых, ровно как в SVG; координата глобальная, не локальная для блока.
        double px = Math.round((region.left() + x + (vertical ? 0 : fraction)) * 10) / 10.0;
        double py = Math.round((region.top() + y + (vertical ? fraction : 0)) * 10) / 10.0;
        if (first) {
            path.moveTo(px, py);
        } else {
            path.lineTo(px, py);
        }
    }

    int countEdges() {
        int count = 0;
        for (int y = 0; y < height() - 1; y++) {
            Contour.checkpoint();
            for (int x = 0; x < width() - 1; x++) {
                count += Integer.bitCount(crossings(x, y));
            }
        }
        // Каждое пересечение имеет две соседние клетки, потому что внешний край снаружи изолинии.
        return count / 2;
    }
}
