package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.water.ShoreDetailMask;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.WaveRandom;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.util.Objects;
import java.util.function.Consumer;

/** Последняя самостоятельная фаза реки: сортированные камни и ориентированные струи. */
public final class RiverStones {
    private static final int MICRO_TRIAL = 2001;
    private static final int FACE_TRIAL = 2002;
    private final RiverLandscapeField landscape;
    private final RiverBankOwnership ownership;
    private final RiverStoneAxis axis;
    private final long seed;

    /**
     * Строит художника без изменения географии или игрового RNG.
     * @param landscape общее неизменяемое поле
     */
    public RiverStones(RiverLandscapeField landscape) {
        this.landscape = Objects.requireNonNull(landscape);
        var geography = landscape.perspective().geometry().topology().geography();
        ownership = new RiverBankOwnership(geography);
        axis = new RiverStoneAxis(landscape.perspective());
        seed = geography.fingerprint();
    }

    /**
     * Планирует ограниченный регион камней.
     * @param area мировая клеточная область
     * @return план полос
     */
    public RiverStonePlan plan(WorldBounds area) {
        return plan(ShorePlan.forArea(area));
    }

    RiverStonePlan plan(ShorePlan visible) {
        return new RiverStonePlan(visible, landscape.perspective(),
                ownership.intersects(RiverStonePlan.owners(visible)));
    }

    /**
     * Рисует полные формы в мировом порядке, маскируя каждую сторону.
     * @param pen мировое перо клеточной сетки
     * @param plan ограниченный регион
     */
    public void draw(Graphics2D pen, RiverStonePlan plan) {
        draw(pen, plan, false, true);
    }

    void draw(Graphics2D pen, RiverStonePlan plan, boolean... sides) {
        RiverCancellation.check();
        if (!plan.active(landscape.perspective())) {
            return;
        }
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / RasterScale.CELL_PIXELS, 1.0 / RasterScale.CELL_PIXELS);
            var transform = local.getTransform();
            validate(transform);
            for (int i = 0; i < plan.strips().count(); i++) {
                var core = plan.core(i);
                var bounds = ShoreDetailMask.bounds(plan.strips(), i, transform);
                if (bounds != null && ownership.intersects(RiverStonePlan.owners(core))) {
                    strip(local, core, bounds, transform, sides);
                }
            }
        } finally {
            local.dispose();
        }
    }

    private static void validate(AffineTransform transform) {
        if (transform.getShearX() != 0 || transform.getShearY() != 0
                || !valid(transform.getScaleX()) || !valid(transform.getScaleY())
                || !Double.isFinite(transform.getTranslateX()) || !Double.isFinite(transform.getTranslateY())) {
            throw new IllegalArgumentException("Нужно прямое масштабирование речных камней");
        }
    }

    private static boolean valid(double scale) {
        return Double.isFinite(scale) && scale >= RasterScale.MIN_RATIO && scale <= 3.000000001;
    }

    private void strip(Graphics2D pen, ShorePlan core, DeviceBounds bounds, AffineTransform transform,
                       boolean... sides) {
        var field = new RiverBankField(landscape, RiverStonePlan.field(core));
        var owners = RiverStonePlan.owners(core);
        // Стороны имеют непересекающиеся физические центры. Внутри каждой
        // сохраняется полный y/x порядок и точный порядок граней камня.
        for (boolean wet : sides) {
            RiverCancellation.check();
            var local = (Graphics2D) pen.create();
            try {
                local.setTransform(new AffineTransform());
                local.clip(ShoreDetailMask.clip(bounds, transform, field::sign, wet));
                local.setTransform(transform);
                visit(owners, field, wet, shape -> paint(local, shape));
            } finally {
                local.dispose();
            }
        }
    }

    private static void paint(Graphics2D pen, RiverStoneShape shape) {
        for (var layer : shape.layers()) {
            RiverCancellation.check();
            pen.setColor(layer.color());
            pen.setComposite(AlphaComposite.SrcOver.derive(layer.opacity()));
            pen.fill(layer.shape(shape.wake()));
        }
    }

    void visit(ShorePlan owners, RiverBankSamples field, boolean wet, Consumer<RiverStoneShape> receiver) {
        var row = new RiverStoneRow(owners.width());
        var generator = new RiverBankMicro(field, row::add);
        for (int y = owners.top(); y < owners.bottom(); y++) {
            RiverCancellation.check();
            for (int x = owners.left(); x < owners.right(); x++) {
                if (ownership.owner(x, y, RiverStonePlan.REACH) && eligible(field.distance(x, y), wet)) {
                    generator.trial(x, y, WaveRandom.forTrial(seed, x, y, MICRO_TRIAL), mark -> { });
                }
            }
            row.drain(y, stone -> emit(stone, receiver));
        }
    }

    private static boolean eligible(float d, boolean wet) {
        return wet ? d > 0 && d < 18 : d < 0 && d > -4.2;
    }

    private void emit(RiverStoneCandidate stone, Consumer<RiverStoneShape> receiver) {
        boolean river = axis.river(stone);
        double direction = river && stone.distance() > 0 && stone.radius() > .8 ? axis.direction(stone) : 0;
        var shape = RiverStoneShape.of(stone, WaveRandom.forTrial(seed, stone.column(), stone.row(), FACE_TRIAL),
                river, direction);
        if (ownership.intersects(shape.footprint())) {
            receiver.accept(shape);
        }
    }
}
