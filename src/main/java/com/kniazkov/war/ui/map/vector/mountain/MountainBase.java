package com.kniazkov.war.ui.map.vector.mountain;

import java.util.List;

/** Рабочий Float32 буфер максимума ломаных конусов; существует только во время одного запроса. */
final class MountainBase {
    private final int left;
    private final int top;
    private final int right;
    private final int bottom;
    private final int width;
    private final float[] values;

    MountainBase(MountainFieldPlan plan, MountainDomain domain, MountainIndex index, List<MountainCone> cones) {
        left = plan.left() - MountainFieldPlan.HALO_X;
        top = plan.top() - MountainFieldPlan.HALO_Y;
        right = plan.right() + MountainFieldPlan.HALO_X;
        bottom = plan.bottom() + MountainFieldPlan.HALO_Y;
        width = right - left;
        values = new float[Math.multiplyExact(width, bottom - top)];
        var candidates = index.region(left, top, right, bottom, cones.size());
        for (int i = candidates.nextSetBit(0); i >= 0; i = candidates.nextSetBit(i + 1)) {
            MountainRandom.checkpoint();
            fill(domain, cones.get(i));
        }
    }

    private void fill(MountainDomain domain, MountainCone cone) {
        double radius = cone.support();
        int x0 = Math.max(Math.max(left, domain.left()), (int) Math.floor(cone.x() - radius));
        int y0 = Math.max(Math.max(top, domain.top()), (int) Math.floor(cone.y() - radius));
        int x1 = Math.min(Math.min(right, domain.right()), (int) Math.floor(cone.x() + radius) + 1);
        int y1 = Math.min(Math.min(bottom, domain.bottom()), (int) Math.floor(cone.y() + radius) + 1);
        var shape = new MountainFacet(cone);
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                int index = index(x, y);
                // Максимум, не сумма: приведение к float после каждого конуса, как Float32Array.
                values[index] = (float) Math.max(values[index], shape.height(x, y));
            }
        }
    }

    float value(int x, int y) {
        if (x < left || x >= right || y < top || y >= bottom) {
            throw new IndexOutOfBoundsException("Выборка вышла за доказанный запас деформации");
        }
        return values[index(x, y)];
    }

    private int index(int x, int y) {
        return (y - top) * width + x - left;
    }

    double interpolate(double x, double y) {
        int i = (int) Math.floor(x);
        int j = (int) Math.floor(y);
        double u = x - i;
        double v = y - j;
        // В макете x,y здесь находятся в исходной сетке с постоянным смещением +4.
        int px = i - MountainDomain.OFFSET;
        int py = j - MountainDomain.OFFSET;
        return (value(px, py) * (1 - u) + value(px + 1, py) * u) * (1 - v)
                + (value(px, py + 1) * (1 - u) + value(px + 1, py + 1) * u) * v;
    }
}
