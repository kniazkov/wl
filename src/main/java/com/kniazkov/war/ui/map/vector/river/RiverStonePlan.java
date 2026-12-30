package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.water.ShoreDetailMask;
import com.kniazkov.war.ui.map.vector.water.ShoreDetailPlan;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;

/** Мировые полосы камней с единственным рядом stable-sort и строгой маской. */
public final class RiverStonePlan {
    static final int REACH = 20;
    private static final int FIELD_HALO = 24;
    private final ShoreDetailPlan strips;
    private final RiverPerspective owner;
    private final boolean active;

    RiverStonePlan(ShorePlan visible, RiverPerspective owner, boolean active) {
        strips = new ShoreDetailPlan(visible);
        for (int i = 0; i < strips.count(); i++) {
            field(core(i));
        }
        this.owner = owner;
        this.active = active;
    }

    ShoreDetailPlan strips() {
        return strips;
    }

    ShorePlan core(int index) {
        return ShoreDetailMask.core(strips, index);
    }

    boolean active(RiverPerspective perspective) {
        if (owner != perspective) {
            throw new IllegalArgumentException("План камней принадлежит другой реке");
        }
        return active;
    }

    static ShorePlan owners(ShorePlan core) {
        return expand(core, REACH);
    }

    static ShorePlan field(ShorePlan core) {
        return expand(core, FIELD_HALO);
    }

    private static ShorePlan expand(ShorePlan core, int halo) {
        return new ShorePlan(Math.subtractExact(core.left(), halo), Math.subtractExact(core.top(), halo),
                Math.addExact(core.right(), halo), Math.addExact(core.bottom(), halo));
    }

    /**
     * Верхняя граница одновременно живых полей, маски, ряда и одной фигуры.
     * @param scale физический масштаб
     * @return рабочие байты без общего индекса и внешних растров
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
            long mask = ShoreDetailMask.scratchBytes(width, height);
            long data = 44L * field.width() * field.height();
            // В одном камне до семи малых фигур, включая преобразованную
            // копию одной струи и временный охват; 4KiB — запас примитивов.
            long paint = data + mask + RiverStoneRow.bytes(owners.width()) + 4096;
            maximum = Math.max(maximum, Math.max(RiverLandscapeField.scratchBytes(field), paint));
        }
        return maximum;
    }
}
