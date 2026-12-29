package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.ShorePlan;

/** Строгая маска всей кривой; самостоятельный маленький запрос не зависит от внешнего блока. */
final class RiverStreakFields {
    private final RiverLandscapeField landscape;
    private final RiverStreakPlan plan;
    private final RiverField primary;
    private final RiverWaveField wet;

    RiverStreakFields(RiverLandscapeField landscape, RiverStreakPlan plan) {
        this.landscape = landscape;
        this.plan = plan;
        primary = landscape.region(plan.field());
        wet = mask(primary);
    }

    RiverStreakGenerator.Source source(RiverStreakShape shape) {
        var bounds = shape.bounds();
        if (!bounds.intersects(plan.visible())) {
            return null;
        }
        var required = required(shape, bounds);
        if (contains(primary.plan(), required)) {
            return wet.wet(bounds, true) ? (x, y) -> sample(primary, x, y) : null;
        }
        // При резком повороте след широкой реки может выйти за обычный
        // 24-пиксельный ореол. Вычисляем всё его поле, а не отвергаем
        // в зависимости от границы запроса. Маленький регион не кешируется.
        var region = landscape.region(required);
        return mask(region).wet(bounds, true) ? (x, y) -> sample(region, x, y) : null;
    }

    private RiverWaveField mask(RiverField field) {
        return new RiverWaveField(field, landscape.perspective().geometry().topology().geography());
    }

    private static ShorePlan required(RiverStreakShape shape, RiverWaveBounds bounds) {
        int x = (int) Math.round(shape.center().x());
        int y = (int) Math.round(shape.center().y());
        var p = new ShorePlan(Math.min(x, bounds.left()), Math.min(y, bounds.top()),
                Math.max(x, bounds.right()) + 1, Math.max(y, bounds.bottom()) + 1);
        if (p.width() > RiverStreakPlan.PATCH_SIDE || p.height() > RiverStreakPlan.PATCH_SIDE) {
            throw new IllegalStateException("След превысил ограниченный ореол");
        }
        return p;
    }

    private static boolean contains(ShorePlan outer, ShorePlan inner) {
        return outer.left() <= inner.left() && outer.top() <= inner.top()
                && outer.right() >= inner.right() && outer.bottom() >= inner.bottom();
    }

    private static RiverStreakSample sample(RiverField field, double x, double y) {
        var p = field.sample((int) Math.round(x), (int) Math.round(y));
        return new RiverStreakSample(p.distance(), p.inland(), p.weights().hill(), p.weights().stone());
    }
}
