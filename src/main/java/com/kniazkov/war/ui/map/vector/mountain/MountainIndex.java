package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.RasterScale;
import java.util.List;
import java.util.BitSet;
import java.util.function.IntConsumer;

/** Упакованные списки кандидатов по исходным клеткам, включая конечный запас за краем карты. */
final class MountainIndex {
    // Центр и отростки выходят менее чем на 3 клетки за мировую границу.
    // Вторая причина запаса: будущая деформация поля на несколько логических пикселей.
    static final int HALO = 3;
    private static final int CELL = RasterScale.CELL_PIXELS;
    private final int side;
    private final int[] offsets;
    private final int[] references;

    MountainIndex(int size, List<MountainCone> cones) {
        side = size + HALO * 2;
        var counts = new int[side * side];
        for (var cone : cones) {
            MountainRandom.checkpoint();
            each(cone, k -> counts[k]++);
        }
        offsets = new int[counts.length + 1];
        for (int i = 0; i < counts.length; i++) {
            offsets[i + 1] = Math.addExact(offsets[i], counts[i]);
            counts[i] = offsets[i];
        }
        references = new int[offsets[counts.length]];
        for (int i = 0; i < cones.size(); i++) {
            MountainRandom.checkpoint();
            int id = i;
            each(cones.get(i), k -> references[counts[k]++] = id);
        }
    }

    private void each(MountainCone cone, IntConsumer consumer) {
        double r = cone.support();
        int left = cell(cone.x() - r);
        int right = cell(cone.x() + r);
        int top = cell(cone.y() - r);
        int bottom = cell(cone.y() + r);
        if (left < 0 || top < 0 || right >= side || bottom >= side) {
            throw new IllegalStateException("Конус выходит за доказанный запас индекса");
        }
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                consumer.accept(y * side + x);
            }
        }
    }

    private static int cell(double coordinate) {
        return (int) Math.floor(coordinate / CELL) + HALO;
    }

    void candidates(double x, double y, IntConsumer consumer) {
        int column = cell(x);
        int row = cell(y);
        if (column < 0 || column >= side || row < 0 || row >= side) {
            return;
        }
        int k = row * side + column;
        for (int i = offsets[k]; i < offsets[k + 1]; i++) {
            consumer.accept(references[i]);
        }
    }

    BitSet region(int left, int top, int right, int bottom, int count) {
        var ids = new BitSet(count);
        int first = Math.clamp(cell(left), 0, side);
        int end = Math.clamp(cell(right - 1) + 1, 0, side);
        int last = Math.clamp(cell(bottom - 1) + 1, 0, side);
        for (int y = Math.clamp(cell(top), 0, side); y < last; y++) {
            MountainRandom.checkpoint();
            for (int i = offsets[y * side + first]; i < offsets[y * side + end]; i++) {
                ids.set(references[i]);
            }
        }
        return ids;
    }

    boolean any(MountainFieldPlan plan) {
        // Та же полуоткрытая область с запасом, что и у MountainBase.
        int first = Math.clamp(cell(plan.left() - MountainFieldPlan.HALO_X), 0, side);
        int end = Math.clamp(cell(plan.right() + MountainFieldPlan.HALO_X - 1) + 1, 0, side);
        int top = Math.clamp(cell(plan.top() - MountainFieldPlan.HALO_Y), 0, side);
        int last = Math.clamp(cell(plan.bottom() + MountainFieldPlan.HALO_Y - 1) + 1, 0, side);
        for (int y = top; y < last; y++) {
            MountainRandom.checkpoint();
            if (offsets[y * side + first] < offsets[y * side + end]) {
                return true;
            }
        }
        return false;
    }

    int references() {
        return references.length;
    }

    int maximum() {
        int max = 0;
        for (int i = 1; i < offsets.length; i++) {
            max = Math.max(max, offsets[i] - offsets[i - 1]);
        }
        return max;
    }

    long bytes() {
        return 4L * (offsets.length + references.length);
    }

}
