package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Перспективные отсчёты реальных хорд с общей метрической координатой. */
public final class RiverPerspective {
    private final RiverGeometry geometry;
    private final RiverArcIndex index;

    /**
     * Строит неизменяемую фазу координат без обращения к игровому RNG.
     * @param geometry принятая геометрия из клеточного графа
     */
    public RiverPerspective(RiverGeometry geometry) {
        this.geometry = geometry;
        index = new RiverArcIndex(geometry);
    }

    /** {@return исходная геометрия, не изменённая перспективным полем} */
    public RiverGeometry geometry() {
        return geometry;
    }

    /**
     * Проецирует мировой логический пиксель через соседние секции.
     * В WATER учитываются лишь отрезки настоящих устьев.
     * @param x мировая абсцисса
     * @param y мировая ордината
     * @return канонический отсчёт
     */
    public RiverChannelPoint sample(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("Некорректная координата русла");
        }
        int col = (int) Math.floor(x / RasterScale.CELL_PIXELS);
        int row = (int) Math.floor(y / RasterScale.CELL_PIXELS);
        var graph = geometry.topology();
        var geography = graph.geography();
        if (col < -1 || row < -1 || col > geography.size() || row > geography.size()) {
            return RiverChannelPoint.EMPTY;
        }
        var cell = new Cell(col, row);
        boolean onlyMouths = geography.contains(cell) && geography.terrain(cell) == Terrain.WATER;
        var projection = new RiverPerspectiveProjection(x, y);
        project(graph, col, row, projection, onlyMouths);
        return projection.point();
    }

    private void project(RiverTopology graph, int col, int row, RiverPerspectiveProjection projection,
                         boolean onlyMouths) {
        int size = graph.geography().size();
        for (int y = Math.max(0, row - 1); y < Math.min(size, row + 2); y++) {
            for (int x = Math.max(0, col - 1); x < Math.min(size, col + 2); x++) {
                int owner = graph.owner(y * size + x);
                var section = geometry.section(owner);
                if (section != null) {
                    index.project(section, owner, projection, onlyMouths);
                }
            }
        }
    }

    float chordTravel(int owner, int chord, boolean last) {
        return index.distance(owner, chord, last);
    }

    /** {@return полезная нагрузка геометрии и общей продольной координаты} */
    public long bytes() {
        return geometry.bytes() + index.bytes();
    }

    /** {@return консервативный максимум численных массивов при подготовке индекса} */
    public long preparationBytes() {
        return geometry.bytes() + index.preparationBytes();
    }
}
