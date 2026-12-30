package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.GroundRoots;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;

/** Временный предикат корней по общей защищённой поверхности. */
final class RiverRoots implements GroundRoots {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private static final int HALO = 72;
    private final RiverLandscapeField landscape;
    private final ShorePlan plan;
    private final boolean openWater;
    private RiverField field;

    RiverRoots(RiverLandscapeField landscape, WorldBounds area, boolean openWater) {
        this.landscape = landscape;
        this.plan = plan(area);
        this.openWater = openWater;
        if (openWater) {
            field = landscape.region(plan);
        }
    }

    @Override
    public boolean dry(double x, double y) {
        int px = Math.toIntExact(Math.round(x * CELL));
        int py = Math.toIntExact(Math.round(y * CELL));
        RiverCancellation.check();
        var topology = landscape.perspective().geometry().topology();
        // Без открытой воды морской отсчёт отрицателен повсюду.
        // RiverDomain ограничивает сушу значением не больше -3.
        if (!openWater && !topology.river(new Cell(Math.floorDiv(px, CELL), Math.floorDiv(py, CELL)))) {
            return true;
        }
        if (contains(px, py)) {
            if (field == null) {
                field = landscape.region(plan);
            }
            return field.sample(px, py).distance() < 0;
        }
        // Крона может пересекать область, хотя её корень далеко вне её.
        // Не подменяем корневой отсчёт ближайшим краем текущего блока.
        return landscape.region(new ShorePlan(px, py, px + 1, py + 1)).sample(px, py).distance() < 0;
    }

    private boolean contains(int x, int y) {
        return x >= plan.left() && x < plan.right() && y >= plan.top() && y < plan.bottom();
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
