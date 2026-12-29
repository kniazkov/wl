package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.water.ShoreField;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.Shoreline;

/** Ограниченный неизменяемый регион, без дублирования массивов осевых координат. */
public final class RiverField {
    private static final int TILE = RasterScale.CELL_PIXELS;
    private static final int GUARD = 4;
    private final RiverPerspective perspective;
    private final Shoreline line;
    private final ShoreField shore;

    RiverField(RiverPerspective perspective, Shoreline line, ShoreField shore) {
        this.perspective = perspective;
        this.line = line;
        this.shore = shore;
    }

    /** {@return согласованная глобальная область отсчётов} */
    public ShorePlan plan() {
        return shore.plan();
    }

    /**
     * Один логический отсчёт, независимый от размера региона или порядка вызова.
     * Дальняя открытая вода сохраняет прежнее значение точно.
     * @param x глобальная колонка
     * @param y глобальная строка
     * @return численная основа следующих материальных фаз
     */
    public RiverFieldPoint sample(int x, int y) {
        float sea = shore.distance(x, y);
        var graph = perspective.geometry().topology();
        var cell = new Cell(Math.floorDiv(x, TILE), Math.floorDiv(y, TILE));
        var channel = perspective.sample(x, y);
        if (!graph.river(cell) && channel.distance() <= -24) {
            var base = shore.base();
            return new RiverFieldPoint(channel, (float) channel.distance(), sea, 0, .49f,
                    new RiverWeights(base.hill(x, y), base.stone(x, y), base.wood(x, y)));
        }
        var weights = RiverWeights.at(graph.geography(), x, y);
        return compose(cell, x, y, sea, channel, weights);
    }

    private RiverFieldPoint compose(Cell cell, int x, int y, float sea, RiverChannelPoint channel,
                                    RiverWeights weights) {
        var graph = perspective.geometry().topology();
        double guard = RiverGuard.distance(graph, cell, x, y);
        double noisy = channel.distance() + RiverFieldMath.ripple((double) x + GUARD, (double) y + GUARD,
                channel, weights.stone(), line::noiseAt);
        double boundary = RiverDomain.boundary(graph.geography(), cell.x(), cell.y(), x, y);
        double protectedChannel = Math.min(boundary, Math.max(noisy, guard));
        boolean inlet = RiverGuard.inlet(graph, cell, x, y);
        // Прежняя береговая кромка не заливает целиком клетку RIVER.
        // Её положительный вход используется только у настоящего устья.
        double open = graph.river(cell) && !inlet ? Math.min(sea, -1) : sea;
        var blend = RiverFieldMath.blend(protectedChannel, open);
        double result = protectedDistance(cell, new Boundary(open, boundary, guard, inlet), blend.distance());
        float face = (float) RiverFieldMath.bankFace(perspective.sample(x, y - 1).distance(),
                perspective.sample(x, y + 1).distance(), line.noiseAt((x + GUARD) / 16.0, (y + GUARD) / 15.0));
        return new RiverFieldPoint(channel, (float) protectedChannel, (float) result, (float) blend.inland(),
                face, weights);
    }

    private double protectedDistance(Cell cell, Boundary b, double value) {
        var graph = perspective.geometry().topology();
        var geography = graph.geography();
        double guarded = Math.min(b.limit(), Math.max(value, b.guard()));
        if (graph.river(cell)) {
            return b.inlet() ? Math.min(b.limit(), Math.max(b.open(), guarded)) : guarded;
        }
        if (geography.contains(cell) && geography.terrain(cell) == Terrain.WATER) {
            // Речной материал может войти в море, но не создаёт плотину
            // или сухую выемку в прежнем поле открытой воды.
            return Math.max(b.open(), guarded);
        }
        // На суше новый канал не создаёт водных клеток.
        return b.open() > 0 ? b.open() : Math.min(0, Math.max(b.open(), guarded));
    }

    private record Boundary(double open, double limit, double guard, boolean inlet) {
    }
}
