package com.kniazkov.war.ui.map.vector;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import java.util.List;
import java.util.Optional;

/** Одинаковая логическая география в двух реализациях карты. */
final class SceneFixtures {
    static final Cell CASTLE = new Cell(3, 3);
    static final Cell FOREST = new Cell(12, 12);
    static final Cell BRIDGE = new Cell(15, 15);

    private SceneFixtures() {
    }

    static WorldMapBuilder builder(int size) {
        return new WorldMapBuilder(size).place(new MapObject(MapObject.Type.CASTLE, CASTLE))
                .place(new MapObject(MapObject.Type.TEMPLE, new Cell(8, 9)))
                .place(new MapObject(MapObject.Type.LIBRARY, new Cell(10, 10)))
                .place(new MapObject(MapObject.Type.RUINS, new Cell(11, 11)))
                .terrain(FOREST, Terrain.FOREST).terrain(BRIDGE, Terrain.RIVER).bridge(BRIDGE)
                .road(new Cell(14, 15)).road(new Cell(16, 15))
                .terrain(new Cell(15, 16), Terrain.RIVER).terrain(new Cell(16, 16), Terrain.WATER)
                .terrain(new Cell(17, 17), Terrain.HILLS).terrain(new Cell(17, 18), Terrain.SWAMP)
                .terrain(new Cell(18, 18), Terrain.MOUNTAINS);
    }

    static WorldMap simple(WorldMap map) {
        return new PlainMap(map);
    }

    private record PlainMap(WorldMap geometry) implements WorldMap {
        @Override
        public int size() {
            return geometry.size();
        }

        @Override
        public boolean contains(Cell cell) {
            return geometry.contains(cell);
        }

        @Override
        public Terrain terrain(Cell cell) {
            return geometry.terrain(cell);
        }

        @Override
        public boolean hasRoad(Cell cell) {
            return geometry.hasRoad(cell);
        }

        @Override
        public boolean hasBridge(Cell cell) {
            return geometry.hasBridge(cell);
        }

        @Override
        public Optional<MapObject> objectAt(Cell cell) {
            return geometry.objectAt(cell);
        }

        @Override
        public List<MapObject> objects(MapObject.Type type) {
            return geometry.objects(type);
        }

        @Override
        public List<Cell> shipExits(Cell cell) {
            return geometry.shipExits(cell);
        }
    }
}
