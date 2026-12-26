package com.kniazkov.war.core.setup.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.IndexedGeometry;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.turn.Computation;

/** Закрытые неизменяемые индексы самой карты, не зависящие от позиции или стороны. */
final class MapGeometry implements IndexedGeometry {
    private final Cell[] cells;
    private final int[] sites;
    private final boolean[] castles;

    MapGeometry(Grid grid, MapObject[] objects) {
        cells = new Cell[grid.area()];
        sites = new int[cells.length];
        castles = new boolean[cells.length];
        for (int y = 0; y < grid.size(); y++) {
            Computation.checkpoint();
            for (int x = 0; x < grid.size(); x++) {
                int index = y * grid.size() + x;
                var object = objects[index];
                cells[index] = new Cell(x, y);
                sites[index] = object == null ? index : grid.index(object.origin());
                castles[index] = object != null && object.type() == MapObject.Type.CASTLE;
            }
        }
    }

    @Override
    public int count() {
        return cells.length;
    }

    @Override
    public Cell cell(int index) {
        return cells[index];
    }

    @Override
    public int site(int index) {
        return sites[index];
    }

    @Override
    public boolean castle(int index) {
        return castles[index];
    }
}
