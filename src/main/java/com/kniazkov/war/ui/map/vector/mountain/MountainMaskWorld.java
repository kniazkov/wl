package com.kniazkov.war.ui.map.vector.mountain;

/** Адаптация горизонтального макета к фактическим отрезкам произвольного направления. */
final class MountainMaskWorld implements MountainMaskRules {
    private static final int VERGE = 8;
    private static final Clearance OPEN = new Clearance(true, Double.POSITIVE_INFINITY);
    private final MountainRoads roads;
    private final MountainPasses passes;

    MountainMaskWorld(MountainTerrain terrain) {
        roads = terrain.roads();
        passes = new MountainPasses(terrain.geometry());
    }

    @Override
    public boolean rock(int column, int row) {
        return passes.rock(column, row);
    }

    @Override
    public Clearance clearance(int x, int y, double depth) {
        // Без синтетической бесконечной оси: расстояния вычисляются до конечных
        // реальных отрезков. Передняя скала сравнивается с дорогой в точке источника,
        // задняя — на экране. Поэтому передний склон может укрыть часть проезда.
        if (roads.count() == 0) {
            return OPEN;
        }
        var screen = roads.nearest(x, y);
        if (screen.isEmpty()) {
            return OPEN;
        }
        var point = screen.orElseThrow();
        double sourceY = y + depth;
        if (sourceY > point.y() + VERGE) {
            var source = roads.nearest(x, sourceY);
            return source.isEmpty() ? OPEN
                    : new Clearance(true, Math.sqrt(source.orElseThrow().squaredDistance()) - VERGE);
        }
        return new Clearance(false, Math.sqrt(point.squaredDistance()) - VERGE);
    }

    @Override
    public boolean protectedPoint(int x, int y) {
        return passes.protectedPoint(x, y);
    }

    @Override
    public boolean contactExcluded(int x, int y) {
        // Для подножия и тени сохраняется вся полоса настоящей дороги, не
        // горизонтальная ось макета; площадки и проходы проверяются тем же индексом.
        return protectedPoint(x, y) || roads.count() > 0
                && roads.nearest(x, y).map(point -> point.squaredDistance() <= 100).orElse(false);
    }

    long payloadBytes() {
        return passes.payloadBytes();
    }
}
