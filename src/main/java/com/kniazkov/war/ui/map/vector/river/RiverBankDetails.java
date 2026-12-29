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
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.Objects;
import java.util.List;
import java.util.function.Consumer;

/** Отдельная речная фаза кромок после продольных следов, до камней. */
public final class RiverBankDetails {
    private static final int STRATA_TRIAL = 2000;
    private static final int MICRO_TRIAL = 2001;
    private final RiverLandscapeField landscape;
    private final RiverBankOwnership ownership;
    private final long seed;

    /**
     * Связывает художника с принятой географией.
     * @param landscape неизменяемый источник речных материалов
     */
    public RiverBankDetails(RiverLandscapeField landscape) {
        this.landscape = Objects.requireNonNull(landscape);
        var geography = landscape.perspective().geometry().topology().geography();
        ownership = new RiverBankOwnership(geography);
        seed = geography.fingerprint();
    }

    /**
     * Готовит региональный план, в котором нет глобального массива деталей.
     * @param area мировая область в клетках
     * @return план всех ограниченных полос
     */
    public RiverBankPlan plan(WorldBounds area) {
        return plan(ShorePlan.forArea(area));
    }

    RiverBankPlan plan(ShorePlan visible) {
        return new RiverBankPlan(visible, landscape.perspective(), ownership.intersects(RiverBankPlan.owners(visible)));
    }

    /**
     * Рисует исходные две группы в общем порядке, строго на соответствующей стороне.
     * @param pen перо мировой клеточной сетки
     * @param plan региональный план
     */
    public void draw(Graphics2D pen, RiverBankPlan plan) {
        draw(pen, plan, false, true);
    }

    void draw(Graphics2D pen, RiverBankPlan plan, boolean... sides) {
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
                RiverCancellation.check();
                var bounds = ShoreDetailMask.bounds(plan.strips(), i, transform);
                if (bounds != null && ownership.intersects(RiverBankPlan.owners(plan.core(i)))) {
                    strip(local, plan.core(i), bounds, transform, sides);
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
            throw new IllegalArgumentException("Нужно прямое масштабирование речной кромки");
        }
    }

    private static boolean valid(double scale) {
        return Double.isFinite(scale) && scale >= RasterScale.MIN_RATIO && scale <= 3.000000001;
    }

    private void strip(Graphics2D pen, ShorePlan core, DeviceBounds bounds,
                       AffineTransform transform, boolean... sides) {
        var field = new RiverBankField(landscape, RiverBankPlan.field(core));
        var owners = RiverBankPlan.owners(core);
        // Перед переходом к другой стороне освобождаем маску. Все мокрые
        // и сухие фигуры имеют непересекающиеся физические пиксели.
        for (boolean wet : sides) {
            var local = (Graphics2D) pen.create();
            try {
                local.setTransform(new AffineTransform());
                local.clip(ShoreDetailMask.clip(bounds, transform, field::sign, wet));
                local.setTransform(transform);
                for (var band : RiverBankBand.values()) {
                    if (band.wet() == wet) {
                        paint(local, owners, field, band);
                    }
                }
            } finally {
                local.dispose();
            }
        }
    }

    private void paint(Graphics2D pen, ShorePlan owners, RiverBankSamples field, RiverBankBand band) {
        // До двух треугольников либо одной более длинной формы на владельца.
        var path = new Path2D.Float(Path2D.WIND_NON_ZERO, 8 * owners.width() * owners.height());
        visit(owners, field, band, mark -> mark.append(path));
        RiverCancellation.check();
        pen.setColor(band.color());
        pen.setComposite(AlphaComposite.SrcOver.derive(band.opacity()));
        pen.fill(path);
    }

    void visit(ShorePlan owners, RiverBankSamples field, RiverBankBand band, Consumer<RiverBankMark> receiver) {
        if (band.phase() == 1) {
            var generator = new RiverBankStrata(field);
            for (int x = owners.left() + 4; x < owners.right() - 4; x++) {
                RiverCancellation.check();
                for (int y = owners.top() + 4; y < owners.bottom() - 4; y++) {
                    if (ownership.owner(x, y)) {
                        strata(generator, x, y, band, receiver);
                    }
                }
            }
        } else {
            var generator = new RiverBankMicro(field);
            for (int y = owners.top(); y < owners.bottom(); y++) {
                RiverCancellation.check();
                for (int x = owners.left(); x < owners.right(); x++) {
                    if (ownership.owner(x, y)) {
                        micro(generator, field, x, y, band, receiver);
                    }
                }
            }
        }
    }

    private void strata(RiverBankStrata generator, int x, int y, RiverBankBand band,
                        Consumer<RiverBankMark> receiver) {
        var marks = new ArrayList<RiverBankMark>(3);
        generator.trial(x, y, WaveRandom.forTrial(seed, x, y, STRATA_TRIAL), marks::add);
        if (!marks.isEmpty() && ownership.intersects(group(marks))) {
            marks.stream().filter(mark -> mark.band() == band).forEach(receiver);
        }
    }

    private static ShorePlan group(List<RiverBankMark> marks) {
        var a = marks.get(0).footprint();
        var b = marks.get(1).footprint();
        var c = marks.get(2).footprint();
        return new ShorePlan(Math.min(a.left(), Math.min(b.left(), c.left())),
                Math.min(a.top(), Math.min(b.top(), c.top())),
                Math.max(a.right(), Math.max(b.right(), c.right())),
                Math.max(a.bottom(), Math.max(b.bottom(), c.bottom())));
    }

    private void micro(RiverBankMicro generator, RiverBankSamples field, int x, int y, RiverBankBand band,
                       Consumer<RiverBankMark> receiver) {
        double distance = field.distance(x, y);
        if (band.wet() ? distance > 0 && distance <= 26 : distance < 0 && distance >= -14) {
            generator.trial(x, y, WaveRandom.forTrial(seed, x, y, MICRO_TRIAL), mark -> {
                if (mark.band() == band && ownership.intersects(mark.footprint())) {
                    receiver.accept(mark);
                }
            });
        }
    }
}
