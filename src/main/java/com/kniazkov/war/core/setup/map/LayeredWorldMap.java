package com.kniazkov.war.core.setup.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import java.util.List;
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

    LayeredWorldMap(Grid grid, byte[] terrain, boolean[] roads, boolean[] bridges, MapObject[] objects) {
        this.grid = grid;
        this.terrain = terrain.clone();
        this.roads = roads.clone();
        this.bridges = bridges.clone();
        this.objects = objects.clone();
        index = new ObjectIndex(grid, this.objects);
    }

    @Override
    public int size() {
        return grid.size();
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
}
