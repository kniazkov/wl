package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.contour.Contour;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MountainRenderMemoryTest {
    @Test
    void allContinuousLegalAnisotropicRatiosFitTheHardBudgetByMonotoneIntervals() {
        // 16x16 блок, максимум 8 клеток + 64 физических пикселя запаса.
        // Округление двух физических границ добавляет не более 1px,
        // округление двух запасов ещё 2px; логическая сетка округляется наружу +3.
        // Нижняя граница интервала максимизирует число логических отсчётов,
        // верхняя максимизирует физический растр. Покрываем и дробный допуск ОС.
        long peak = 0;
        for (int i = 0; i <= 28; i++) {
            for (int j = 0; j <= 28; j++) {
                var x = axis(i);
                var y = axis(j);
                long bound = combined(x, y);
                peak = Math.max(peak, bound);
                assertTrue(bound <= RasterCache.DEFAULT_BUDGET, "Границы масштаба " + i + " " + j + " " + bound);
            }
        }
        assertTrue(peak > 120_000_000L);
    }

    private static Axis axis(int index) {
        double low = .25 + index / 16.0;
        double high = Math.min(2.000000001, low + 1 / 16.0);
        return new Axis((int) Math.ceil(576 * high + 1), (int) Math.ceil(1152 * high + 131),
                (int) Math.ceil(1152 + 131 / low + 3));
    }

    private static long combined(Axis x, Axis y) {
        int margin = (int) Math.ceil(MountainField.MAX_HEIGHT) + 1;
        var plan = new MountainRenderPlan(new MountainScreePlan(
                new MountainProjectionPlan(0, 0, x.logical(), y.logical(), margin)));
        var mask = plan.scree().contacts().maskPlan();
        var source = mask.sourcePlan();
        // Не более десяти конусов на клетку (8 собственных и 2 кардинальные седловины).
        long projection = source.resultBytes() + source.baseBytes() + mask.resultBytes()
                + 8L * ((10L * 256 * 256 + 63) / 64);
        long mountain = Math.max(Math.max(projection, MountainMasker.scratchBytes(mask)),
                Math.max(plan.contourPhaseBytes(), plan.scree().scratchBytes()));
        // Даже если все 2*(256+4)^2 бугра амплитудой <20 одновременно
        // в одной корзине, sqrt(sum of squares) < 8000. Запас трёх колонок.
        long hills = 12L * x.logical() * y.logical() + 12L * (y.logical() + 8000 + 7)
                + Contour.scratchBytes(plan.region());
        long rasterAndGround = 4L * x.inner() * y.inner() + 8L * x.padded() * y.padded();
        return Math.addExact(rasterAndGround, Math.max(hills, mountain));
    }

    @Test
    void absoluteContourPhaseIncludesBothExpandedFieldsAndExactlyOnePath() {
        int side = MountainFieldPlan.BLOCK_SIDE;
        var plan = new MountainRenderPlan(new MountainScreePlan(new MountainProjectionPlan(0, 0, side, side,
                (int) Math.ceil(MountainField.MAX_HEIGHT) + 1)));
        assertEquals(plan.scree().contacts().scratchBytes() + Contour.scratchBytes(plan.region()),
                plan.contourPhaseBytes());
        assertEquals(side, plan.region().width());
        assertEquals(side + 32, plan.scree().contacts().maskPlan().width());
        assertTrue(plan.contourPhaseBytes() <= RasterCache.DEFAULT_BUDGET);
    }

    private record Axis(int inner, int padded, int logical) {
    }
}
