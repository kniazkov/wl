package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.WaveRandom;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.util.Objects;
import java.util.function.Consumer;

/** Отдельная фаза продольных следов после принятой ветровой ряби. */
public final class RiverStreaks {
    private static final int STREAK_TRIAL = 1000;
    private final RiverLandscapeField landscape;
    private final RiverPerspective perspective;

    /**
     * Принимает общее неизменяемое поле, не создаёт граф течения или игровое состояние.
     * @param landscape принятая география и перспектива
     */
    public RiverStreaks(RiverLandscapeField landscape) {
        this.landscape = Objects.requireNonNull(landscape);
        perspective = landscape.perspective();
    }

    /**
     * Планирует ограниченную область и точное число возможных испытаний.
     * @param area рабочая область в клетках
     * @return план регионального художника
     */
    public RiverStreakPlan plan(WorldBounds area) {
        return plan(ShorePlan.forArea(area));
    }

    RiverStreakPlan plan(ShorePlan visible) {
        var size = perspective.geometry().topology().geography().size();
        var owners = RiverStreakPlan.owners(visible, size);
        int trials = 0;
        for (int y = owners.top(); y < owners.bottom(); y++) {
            RiverCancellation.check();
            for (int x = owners.left(); x < owners.right(); x++) {
                trials = Math.addExact(trials, new RiverSectionCourse(perspective, y * size + x).trials());
            }
        }
        return new RiverStreakPlan(visible, trials, perspective);
    }

    /**
     * Верхняя граница региона и отдельной фазы контуров.
     * @param plan ограниченный план
     * @return рабочий резерв без внешних растров и общего индекса
     */
    public long scratchBytes(RiverStreakPlan plan) {
        plan.validate(perspective);
        return plan.trials() == 0 ? 0 : plan.scratchBytes();
    }

    /**
     * Три составные краски в едином каноническом порядке. В #327
     * отдельная фаза следов идёт после RiverWaves и до береговых деталей.
     * @param pen перо мировой клеточной сетки
     * @param plan рабочая область
     */
    public void draw(Graphics2D pen, RiverStreakPlan plan) {
        RiverCancellation.check();
        plan.validate(perspective);
        if (plan.trials() == 0) {
            return;
        }
        var fields = new RiverStreakFields(landscape, plan);
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / RasterScale.CELL_PIXELS, 1.0 / RasterScale.CELL_PIXELS);
            for (var band : RiverStreakBand.values()) {
                var path = new Path2D.Float(Path2D.WIND_NON_ZERO, 5 * plan.trials());
                visit(plan, fields, band, mark -> mark.append(path));
                local.setColor(band.color());
                local.setComposite(AlphaComposite.SrcOver.derive(band.opacity()));
                local.fill(path);
            }
            RiverCancellation.check();
        } finally {
            local.dispose();
        }
    }

    void visit(RiverStreakPlan plan, RiverStreakFields fields, RiverStreakBand band,
               Consumer<RiverStreakMark> receiver) {
        var geography = perspective.geometry().topology().geography();
        var owners = RiverStreakPlan.owners(plan.visible(), geography.size());
        var generator = new RiverStreakGenerator(fields::source, mark -> {
            if (mark.band() == band) {
                receiver.accept(mark);
            }
        });
        for (int y = owners.top(); y < owners.bottom(); y++) {
            RiverCancellation.check();
            for (int x = owners.left(); x < owners.right(); x++) {
                var course = new RiverSectionCourse(perspective, y * geography.size() + x);
                for (int trial = 0; trial < course.trials(); trial++) {
                    RiverCancellation.check();
                    generator.trial(course, WaveRandom.forTrial(geography.fingerprint(), x, y, STREAK_TRIAL + trial));
                }
            }
        }
    }
}
