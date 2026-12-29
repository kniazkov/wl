package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.water.ShoreDetailMask;
import com.kniazkov.war.ui.map.vector.water.ShoreDetailPlan;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;

/** Региональный план двух фаз декора; исходные поля остаются неизменяемыми. */
public final class RiverBankPlan {
    private static final int FIELD_HALO = 24;
    private static final int OWNER_HALO = 16;
    private final ShoreDetailPlan strips;
    private final RiverPerspective owner;
    private final boolean active;

    RiverBankPlan(ShorePlan visible, RiverPerspective owner, boolean active) {
        strips = new ShoreDetailPlan(visible);
        // Проверяем запас каждой полосы до создания массива.
        for (int i = 0; i < strips.count(); i++) {
            field(core(i));
        }
        this.owner = owner;
        this.active = active;
    }

    /** {@return видимая рабочая область} */
    public ShorePlan visible() {
        return strips.visible();
    }

    ShoreDetailPlan strips() {
        return strips;
    }

    ShorePlan core(int index) {
        return ShoreDetailMask.core(strips, index);
    }

    boolean active(RiverPerspective perspective) {
        if (owner != perspective) {
            throw new IllegalArgumentException("План не принадлежит этой реке");
        }
        return active;
    }

    static ShorePlan owners(ShorePlan core) {
        return expand(core, OWNER_HALO);
    }

    static ShorePlan field(ShorePlan core) {
        return expand(core, FIELD_HALO);
    }

    private static ShorePlan expand(ShorePlan core, int halo) {
        return new ShorePlan(Math.subtractExact(core.left(), halo), Math.subtractExact(core.top(), halo),
                Math.addExact(core.right(), halo), Math.addExact(core.bottom(), halo));
    }

    /**
     * Верхняя граница одной полосы: два набора численных отсчётов, один
     * составной цвет и одна строгая маска. Не включает внешние растры.
     * @param scale физический масштаб
     * @return байты максимальной одновременно живой фазы
     */
    public long scratchBytes(RasterScale scale) {
        if (!active) {
            return 0;
        }
        long maximum = 0;
        for (int i = 0; i < strips.count(); i++) {
            var core = core(i);
            var field = field(core);
            var owners = owners(core);
            long width = (long) Math.ceil((core.width() - 1) * scale.x()) + 2;
            long height = (long) Math.ceil((core.height() - 1) * scale.y()) + 2;
            long path = 72L * owners.width() * owners.height();
            long mask = ShoreDetailMask.scratchBytes(width, height);
            long data = 44L * field.width() * field.height();
            maximum = Math.max(maximum, Math.max(RiverLandscapeField.scratchBytes(field), data + path + mask));
        }
        return maximum;
    }
}
