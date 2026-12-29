package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.RasterScale;
import java.util.Objects;

/**
 * Канонические горизонтальные полосы мелких береговых фигур.
 * Внешние границы запроса не определяют положение внутренних полос.
 * @param visible логическая область рабочего изображения с крайними узлами
 */
public record ShoreDetailPlan(ShorePlan visible) {
    static final int CORE = 256;
    static final int OWNER_HALO = 20;
    static final int FIELD_HALO = 24;

    /** Проверяет полный запас до выделения массивов. */
    public ShoreDetailPlan {
        Objects.requireNonNull(visible);
        expand(visible, FIELD_HALO);
    }

    /** {@return число канонических полос, включая неполные крайние} */
    public int count() {
        int last = Math.max(visible.top(), visible.bottom() - 2);
        return Math.floorDiv(last, CORE) - Math.floorDiv(visible.top(), CORE) + 1;
    }

    ShorePlan core(int index) {
        if (index < 0 || index >= count()) {
            throw new IndexOutOfBoundsException("Полоса вне берега");
        }
        long line = ((long) Math.floorDiv(visible.top(), CORE) + index) * CORE;
        int top = (int) Math.max(visible.top(), line);
        int bottom = (int) Math.min(visible.bottom(), line + CORE + 1);
        return new ShorePlan(visible.left(), top, visible.right(), bottom);
    }

    static ShorePlan owners(ShorePlan core) {
        return expand(core, OWNER_HALO);
    }

    static ShorePlan field(ShorePlan core) {
        return expand(core, FIELD_HALO);
    }

    private static ShorePlan expand(ShorePlan plan, int halo) {
        return new ShorePlan(Math.subtractExact(plan.left(), halo), Math.subtractExact(plan.top(), halo),
                Math.addExact(plan.right(), halo), Math.addExact(plan.bottom(), halo));
    }

    /**
     * Максимум живых рабочих массивов одной полосы: пять Float32 полей,
     * путь пиксельной маски и один путь деталей. В фазе blur нет путей.
     * Внешние изображения резервирует владелец растеризатора.
     * @param scale итоговый физический масштаб
     * @return полезная нагрузка в байтах
     */
    public long scratchBytes(RasterScale scale) {
        return scratchBytes(scale.x(), scale.y());
    }

    long scratchBytes(double x, double y) {
        return phaseBytes(x, y, false);
    }

    /**
     * Рассчитывает верхнюю границу последней фазы деталей.
     * @param scale итоговый физический масштаб
     * @return максимум фазы камней с одним примитивным рядом и одной гранью
     */
    public long stoneBytes(RasterScale scale) {
        return phaseBytes(scale.x(), scale.y(), true);
    }

    private long phaseBytes(double x, double y, boolean stones) {
        long maximum = 0;
        for (int i = 0; i < count(); i++) {
            var core = core(i);
            var field = field(core);
            var owners = owners(core);
            long details = stones ? StoneRow.bytes(owners.width()) + 72 : 72L * owners.width() * owners.height();
            // Даже дробный внешний край добавляет не более двух пикселей.
            long width = (long) Math.ceil((core.width() - 1) * x) + 2;
            long height = (long) Math.ceil((core.height() - 1) * y) + 2;
            long mask = ShoreSideClip.scratchBytes(width, height);
            long paint = 20L * field.width() * field.height() + mask + details;
            maximum = Math.max(maximum, Math.max(Shoreline.scratchBytes(field), paint));
        }
        return maximum;
    }
}
