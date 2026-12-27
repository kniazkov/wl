package com.kniazkov.war.ui.map.vector.hill;

import java.awt.geom.Path2D;

/** Неявный граф пересечений одной изолинии с глобальной логической сеткой. */
final class HillContourGrid {
    private final HillProjection projection;
    private final HillProjectionPlan plan;
    private final int direction;
    private final double level;

    HillContourGrid(HillProjection projection, int direction, double level) {
        this.projection = projection;
        plan = projection.plan();
        this.direction = direction;
        this.level = level;
    }

    int width() {
        return plan.width();
    }

    int height() {
        return plan.height();
    }

    int edgeCapacity() {
        return Math.multiplyExact(2, width() * height());
    }

    private double value(int x, int y) {
        // Нулевая внешняя рамка закрывает контуры за рабочим ореолом; исходная проекция не меняется.
        if (x == 0 || y == 0 || x == width() - 1 || y == height() - 1) {
            return -level;
        }
        return projection.shade(plan.left() + x, plan.top() + y) * direction - level;
    }

    int crossings(int x, int y) {
        int mask = (value(x, y) > 0 ? 1 : 0) | (value(x + 1, y) > 0 ? 2 : 0)
                | (value(x + 1, y + 1) > 0 ? 4 : 0) | (value(x, y + 1) > 0 ? 8 : 0);
        // У ребра i разные знаки углов i и i+1 (верх, право, низ, лево).
        return (mask ^ (mask >>> 1 | mask << 3)) & 15;
    }

    int paired(int x, int y, int side) {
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
        double px = Math.round((plan.left() + x + (vertical ? 0 : fraction)) * 10) / 10.0;
        double py = Math.round((plan.top() + y + (vertical ? fraction : 0)) * 10) / 10.0;
        if (first) {
            path.moveTo(px, py);
        } else {
            path.lineTo(px, py);
        }
    }

    int countEdges() {
        int count = 0;
        for (int y = 0; y < height() - 1; y++) {
            HillProjector.checkpoint();
            for (int x = 0; x < width() - 1; x++) {
                count += Integer.bitCount(crossings(x, y));
            }
        }
        // Каждое пересечение имеет две соседние клетки, потому что внешний край нулевой.
        return count / 2;
    }
}
