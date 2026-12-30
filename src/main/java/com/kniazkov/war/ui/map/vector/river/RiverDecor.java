package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.util.Objects;

/** Четыре последовательные фазы речного декора после контуров, пока вне GamePanel. */
public final class RiverDecor {
    private final RiverWaves waves;
    private final RiverStreaks streaks;
    private final RiverBankDetails banks;
    private final RiverStones stones;

    /**
     * Общая неизменяемая геометрия для всех фаз.
     * @param landscape принятое поле реки и открытой воды
     */
    public RiverDecor(RiverLandscapeField landscape) {
        Objects.requireNonNull(landscape);
        waves = new RiverWaves(landscape);
        streaks = new RiverStreaks(landscape);
        banks = new RiverBankDetails(landscape);
        stones = new RiverStones(landscape);
    }

    /**
     * Планирует все четыре фазы одного региона.
     * @param area рабочая мировая область
     * @return ограниченный связанный план
     */
    public RiverDecorPlan plan(WorldBounds area) {
        RiverCancellation.check();
        return new RiverDecorPlan(waves.plan(area), streaks.plan(area), banks.plan(area), stones.plan(area), this);
    }

    /**
     * Фазы исполняются последовательно: резерв равен максимуму, а не сумме.
     * @param plan рабочий регион
     * @param scale физический масштаб
     * @return пиковая полезная нагрузка без индекса и внешних изображений
     */
    public long scratchBytes(RiverDecorPlan plan, RasterScale scale) {
        plan.validate(this);
        return Math.max(Math.max(waves.scratchBytes(plan.waves), streaks.scratchBytes(plan.streaks)),
                Math.max(plan.banks.scratchBytes(scale), plan.stones.scratchBytes(scale)));
    }

    /**
     * A — рябь и блики, B — продольные следы, C — кромки, D — камни и струи.
     * @param pen мировое перо клеточной сетки
     * @param plan рабочая область
     */
    public void draw(Graphics2D pen, RiverDecorPlan plan) {
        draw(pen, plan, () -> { }, () -> { });
    }

    // Морские C/D выполняются перед соответствующим речным проходом,
    // а общий A никогда не вызывается вторично для открытой воды.
    void draw(Graphics2D pen, RiverDecorPlan plan, Runnable seaBanks, Runnable seaStones) {
        plan.validate(this);
        RiverCancellation.check();
        waves.draw(pen, plan.waves);
        streaks.draw(pen, plan.streaks);
        seaBanks.run();
        banks.draw(pen, plan.banks);
        seaStones.run();
        stones.draw(pen, plan.stones);
    }
}
