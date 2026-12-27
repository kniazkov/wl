package com.kniazkov.war.ui.map.vector.mountain;

/** Проход одной колонки снизу вверх, точная геометрия видимого источника и тона. */
final class MountainProjectionColumn {
    private static final int OFFSET = MountainDomain.OFFSET;
    private final int x;
    private final MountainSurface heights;
    private final MountainNoise noise;
    private final MountainDomain domain;
    private final MountainProjectionBuffer output;
    private int last;
    private double previousY;
    private double previousDepth;
    private double previousTone;
    private double front;

    MountainProjectionColumn(int x, MountainSurface heights, MountainNoise noise,
                             MountainDomain domain, MountainProjectionBuffer output) {
        this.x = x;
        this.heights = heights;
        this.noise = noise;
        this.domain = domain;
        this.output = output;
    }

    void project(MountainProjectionPlan plan) {
        last = Math.min(plan.bottom(), domain.screenRows() - 2 - OFFSET) + OFFSET;
        int top = Math.max(plan.top() - 1, 1 - OFFSET) + OFFSET;
        if (last < top) {
            return;
        }
        int start = start(plan.margin());
        for (int j = start; j >= top && last >= top; j--) {
            double height = height(j);
            double py = j - height;
            double value = light(j);
            cross(j, height, py, value, top);
            previousY = py;
            previousDepth = height;
            previousTone = value;
        }
        if (last >= top) {
            throw new IllegalStateException("Не завершена колонка проекции гор");
        }
    }

    private int start(int margin) {
        int prior = last + margin;
        if (prior >= domain.rows() - 2) {
            // Точное исходное начало mountainRange у нижней границы всей исходной сетки.
            previousY = domain.rows();
            front = domain.rows();
            return domain.rows() - 2;
        }
        // prior - height(prior) > last, поэтому до первой подготовительной строки
        // не нужен проход от нижнего края мира. Её собственный тон не публикуется.
        previousDepth = height(prior);
        previousY = prior - previousDepth;
        previousTone = light(prior);
        front = Double.NEGATIVE_INFINITY;
        return prior - 1;
    }

    private void cross(int j, double height, double py, double value, int top) {
        while (last >= py && last >= top) {
            double t = (last - py) / (previousY - py);
            double thickness = height + t * (previousDepth - height);
            double val = value + t * (previousTone - value);
            if (front - j - t > 3 && last < domain.screenRows() - 2) {
                output.boost(x, last + 1 - OFFSET);
                val -= 0.19;
            }
            front = j + t;
            if (thickness < 12) {
                val -= 0.135 * (1 - thickness / 12);
            }
            output.write(x, last - OFFSET, front - OFFSET, thickness, val);
            last--;
        }
    }

    private double height(int j) {
        return heights.height(x, j - OFFSET);
    }

    private double light(int j) {
        int y = j - OFFSET;
        double dx = (heights.height(x + 1, y) - (double) heights.height(x - 1, y)) * 0.5;
        double dy = (heights.height(x, y + 1) - (double) heights.height(x, y - 1)) * 0.5;
        double light = (0.93 * dx - 0.18 * dy + 0.58) / Math.sqrt(1 + dx * dx + dy * dy);
        return 0.255 + 0.46 * light + 0.25 * height(j) / 52 + 0.093 * noise.value(x + OFFSET, j);
    }
}
