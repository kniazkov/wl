package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Каноническая геометрия русла, общая для всех регионов растеризации. */
public final class RiverGeometry {
    private final RiverTopology topology;
    private final RiverSection[] sections;
    private final long bytes;

    /**
     * Готовит только мировые векторные примитивы, а не растр.
     * @param topology исходный компактный граф связей
     */
    public RiverGeometry(RiverTopology topology) {
        this.topology = topology;
        sections = new RiverSection[topology.length()];
        long payload = topology.bytes();
        for (int i = 0; i < sections.length; i++) {
            if (i % topology.geography().size() == 0) {
                RiverCancellation.check();
            }
            if (topology.river(topology.cell(i)) && topology.owner(i) == i) {
                var section = new RiverSection(topology, i);
                sections[i] = section;
                payload += section.bytes();
            }
        }
        bytes = payload;
    }

    /** {@return исходный граф с реальными связями и мостами} */
    public RiverTopology topology() {
        return topology;
    }

    /** {@return полезная нагрузка численных полей и хорд без заголовков объектов Java} */
    public long bytes() {
        return bytes;
    }

    /**
     * Проецирует произвольную мировую точку. Запрос не зависит от размера
     * внешнего блока, порядка соседних запросов и границ изображения.
     * @param x логический мировой пиксель
     * @param y логический мировой пиксель
     * @return знаковый отсчёт, поперечник и ось ближайшей части русла
     */
    public RiverSample sample(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("Некорректная координата русла");
        }
        int scale = RasterScale.CELL_PIXELS;
        int col = (int) Math.floor(x / scale);
        int row = (int) Math.floor(y / scale);
        var geography = topology.geography();
        var cell = new Cell(col, row);
        if (col < -1 || row < -1 || col > geography.size() || row > geography.size()) {
            return new RiverSample(-RiverProjection.FAR, 0, 1, 0);
        }
        boolean onlyMouths = geography.contains(cell) && geography.terrain(cell) == Terrain.WATER;
        var projection = new RiverProjection(x, y);
        project(col, row, projection, onlyMouths);
        return projection.sample(RiverDomain.boundary(geography, col, row, x, y));
    }

    int sectionSlots() {
        return sections.length;
    }

    RiverSection section(int index) {
        return sections[index];
    }

    private void project(int col, int row, RiverProjection projection, boolean onlyMouths) {
        int size = topology.geography().size();
        for (int j = Math.max(0, row - 1); j < Math.min(size, row + 2); j++) {
            for (int i = Math.max(0, col - 1); i < Math.min(size, col + 2); i++) {
                int index = j * size + i;
                int owner = topology.owner(index);
                if (sections[owner] != null) {
                    sections[owner].project(projection, onlyMouths);
                }
            }
        }
    }
}
