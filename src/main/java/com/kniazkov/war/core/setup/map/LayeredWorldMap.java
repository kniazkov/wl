package com.kniazkov.war.core.setup.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.IndexedGeometry;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Снимок четырёх слоёв. Все объекты, на которые ссылаются клетки, неизменяемы.
 */
final class LayeredWorldMap implements WorldMap {
    private static final Terrain[] TYPES = Terrain.values();

    private final Grid grid;
    private final byte[] terrain;
    private final boolean[] roads;
    private final boolean[] bridges;
    private final MapObject[] objects;
    private final ObjectIndex index;
    private final ShipExits exits;
    private volatile IndexedGeometry geometry;

    LayeredWorldMap(Grid grid, byte[] terrain, boolean[] roads, boolean[] bridges, MapObject[] objects,
                    Map<Cell, Cell> outlets) {
        this.grid = grid;
        this.terrain = terrain.clone();
        this.roads = roads.clone();
        this.bridges = bridges.clone();
        this.objects = objects.clone();
        index = new ObjectIndex(grid, this.objects);
        exits = new ShipExits(this, outlets);
    }

    @Override
    public int size() {
        return grid.size();
    }

    @Override
    public Optional<IndexedGeometry> indexedGeometry() {
        var ready = geometry;
        return Optional.of(ready == null ? initializeGeometry() : ready);
    }

    private synchronized IndexedGeometry initializeGeometry() {
        // Не создаём индекс для карт-кандидатов генерации до первого запроса P03.
        // Отменённое построение не публикует частично заполненные массивы.
        if (geometry == null) {
            geometry = new MapGeometry(grid, objects);
        }
        return geometry;
    }

    @Override
    public boolean contains(Cell cell) {
        return grid.contains(cell);
    }

    @Override
    public Terrain terrain(Cell cell) {
        return TYPES[Byte.toUnsignedInt(terrain[grid.index(cell)])];
    }

    @Override
    public boolean hasRoad(Cell cell) {
        return roads[grid.index(cell)];
    }

    @Override
    public boolean hasBridge(Cell cell) {
        return bridges[grid.index(cell)];
    }

    @Override
    public Optional<MapObject> objectAt(Cell cell) {
        return Optional.ofNullable(objects[grid.index(cell)]);
    }

    @Override
    public List<MapObject> objects(MapObject.Type type) {
        return index.objects(type);
    }

    @Override
    public List<Cell> shipExits(Cell cell) {
        MapObject castle = objectAt(cell).filter(object -> object.type() == MapObject.Type.CASTLE)
                .orElseThrow(() -> new IllegalArgumentException("Нет замка " + cell));
        return exits.at(castle.origin());
    }
}
