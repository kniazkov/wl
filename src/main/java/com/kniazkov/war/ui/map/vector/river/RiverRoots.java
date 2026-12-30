package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.GroundRoots;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;

/** Временный предикат корней по общей защищённой поверхности. */
final class RiverRoots implements GroundRoots {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private static final int HALO = 72;
    private final RiverLandscapeField landscape;
    private final RiverField field;

    RiverRoots(RiverLandscapeField landscape, WorldBounds area) {
        this.landscape = landscape;
        field = landscape.region(plan(area));
    }

    @Override
    public boolean dry(double x, double y) {
        int px = Math.toIntExact(Math.round(x * CELL));
        int py = Math.toIntExact(Math.round(y * CELL));
        var region = field.plan();
        if (px >= region.left() && px < region.right() && py >= region.top() && py < region.bottom()) {
            return field.sample(px, py).distance() < 0;
        }
        // Крона может пересекать область, хотя её корень далеко вне её.
        // Не подменяем корневой отсчёт ближайшим краем текущего блока.
        return landscape.region(new ShorePlan(px, py, px + 1, py + 1)).sample(px, py).distance() < 0;
    }

    static long scratchBytes(WorldBounds area) {
        var plan = plan(area);
        return Math.max(RiverLandscapeField.scratchBytes(plan),
                20L * plan.width() * plan.height()
                        + RiverLandscapeField.scratchBytes(new ShorePlan(0, 0, 1, 1)));
    }

    private static ShorePlan plan(WorldBounds area) {
        var base = ShorePlan.forArea(area);
        int dx = Math.min(HALO, (ShorePlan.MAX_SIDE - base.width()) / 2);
        int dy = Math.min(HALO, (ShorePlan.MAX_SIDE - base.height()) / 2);
        return new ShorePlan(base.left() - dx, base.top() - dy, base.right() + dx, base.bottom() + dy);
    }
}
