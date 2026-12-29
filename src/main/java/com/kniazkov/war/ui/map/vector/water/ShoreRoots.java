package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.GroundRoots;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;

/** Ограниченный снимок кромки для корней; никакой окраски или игровой проходимости. */
final class ShoreRoots implements GroundRoots {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private static final int HALO = 72;
    private final Shoreline line;
    private final ShoreField field;

    ShoreRoots(Shoreline line, WorldBounds area) {
        this.line = line;
        field = line.sample(plan(area));
    }

    static long scratchBytes(WorldBounds area) {
        // Запрос одиночной опоры за пределами поля выполняется при живом
        // основном снимке (крона может выступать далеко за рабочий растр).
        var plan = plan(area);
        return Math.max(Shoreline.scratchBytes(plan),
                20L * plan.width() * plan.height() + Shoreline.scratchBytes(new ShorePlan(0, 0, 1, 1)));
    }

    private static ShorePlan plan(WorldBounds area) {
        var base = ShorePlan.forArea(area);
        int dx = Math.min(HALO, (ShorePlan.MAX_SIDE - base.width()) / 2);
        int dy = Math.min(HALO, (ShorePlan.MAX_SIDE - base.height()) / 2);
        return new ShorePlan(base.left() - dx, base.top() - dy, base.right() + dx, base.bottom() + dy);
    }

    @Override
    public boolean dry(double x, double y) {
        int px = Math.toIntExact(Math.round(x * CELL));
        int py = Math.toIntExact(Math.round(y * CELL));
        var plan = field.plan();
        if (px >= plan.left() && px < plan.right() && py >= plan.top() && py < plan.bottom()) {
            return field.distance(px, py) < 0;
        }
        // Такой же глобальный отсчёт с полным halo blur. Не подставляем
        // край текущего блока: от него не может зависеть наличие дерева.
        return line.sample(new ShorePlan(px, py, px + 1, py + 1)).distance(px, py) < 0;
    }
}
