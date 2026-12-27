package com.kniazkov.war.ui.map.vector.hill;

import com.kniazkov.war.ui.map.vector.RasterScale;
import java.util.List;
import java.util.function.IntConsumer;

/** Компактный CSR-индекс: только ссылки локальных бугров на клетки, в исходном порядке. */
final class HillIndex {
    private final HillMask mask;
    private final List<HillBump> bumps;
    private final int[] offsets;
    private final int[] references;
    private final double maxHeight;

    HillIndex(HillMask mask, List<HillBump> bumps) {
        this.mask = mask;
        this.bumps = bumps;
        int cells = mask.width() * mask.height();
        int[] cursors = new int[cells];
        for (var bump : bumps) {
            HillRelief.checkpoint();
            eachCell(bump, cell -> cursors[cell]++);
        }
        offsets = new int[cells + 1];
        for (int cell = 0; cell < cells; cell++) {
            offsets[cell + 1] = Math.addExact(offsets[cell], cursors[cell]);
            cursors[cell] = offsets[cell];
        }
        references = new int[offsets[cells]];
        for (int i = 0; i < bumps.size(); i++) {
            HillRelief.checkpoint();
            int id = i;
            eachCell(bumps.get(i), cell -> references[cursors[cell]++] = id);
        }
        maxHeight = calculateMax();
    }

    private void eachCell(HillBump bump, IntConsumer consumer) {
        int left = Math.max(0, cell(bump.x() - bump.margin()));
        int right = Math.min(mask.width() - 1, cell(bump.x() + bump.margin()));
        int top = Math.max(0, cell(bump.y() - bump.margin()));
        int bottom = Math.min(mask.height() - 1, cell(bump.y() + bump.margin()));
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                consumer.accept(y * mask.width() + x);
            }
        }
    }

    private static int cell(double coordinate) {
        return (int) Math.floor(coordinate / RasterScale.CELL_PIXELS);
    }

    int bucket(double x, double y) {
        // Выборка идёт по неискажённой координате с продолжением крайней клетки, как в оригинале.
        return Math.clamp(cell(y), 0, mask.height() - 1) * mask.width()
                + Math.clamp(cell(x), 0, mask.width() - 1);
    }

    double squaredHeight(int cell, double u, double v) {
        double result = 0;
        for (int i = offsets[cell]; i < offsets[cell + 1]; i++) {
            result += bumps.get(references[i]).squaredHeight(u, v);
        }
        return result;
    }

    private double calculateMax() {
        double maximum = 0;
        for (int cell = 0; cell < offsets.length - 1; cell++) {
            double sum = 0;
            for (int i = offsets[cell]; i < offsets[cell + 1]; i++) {
                double amp = bumps.get(references[i]).amplitude();
                sum += amp * amp;
            }
            maximum = Math.max(maximum, sum);
        }
        // exp(-d/2) <= 1. Для любой точки её сумма не превосходит сумму амплитуд её корзины.
        return maximum == 0 ? 0 : Math.nextUp(Math.sqrt(maximum));
    }

    double maxHeight() {
        return maxHeight;
    }

    int referenceCount() {
        return references.length;
    }

    int maxBucketSize() {
        int maximum = 0;
        for (int cell = 0; cell < offsets.length - 1; cell++) {
            maximum = Math.max(maximum, offsets[cell + 1] - offsets[cell]);
        }
        return maximum;
    }

    long bytes() {
        return 4L * (offsets.length + references.length);
    }
}
