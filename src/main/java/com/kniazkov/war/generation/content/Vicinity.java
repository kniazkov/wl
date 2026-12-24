package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import java.util.HashSet;
import java.util.Set;

/** Поправки к весам по доступным за три шага окрестностям всех четырёх клеток замка. */
record Vicinity(boolean forest, boolean rough, boolean open) {
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    boolean favors(UnitType type) {
        return forest && type == TYPES.archer() || rough && type == TYPES.orc() || open && type == TYPES.cavalry();
    }

    static Vicinity around(WorldMap map, Cell castle, Set<Cell> controls) {
        Set<Cell> area = nearby(map, castle);
        int trees = 0;
        int hills = 0;
        int plains = 0;
        for (Cell cell : area) {
            if (map.hasRoad(cell)) {
                plains++;
            } else {
                switch (map.terrain(cell)) {
                    case PLAIN -> plains++;
                    case FOREST -> trees++;
                    case SWAMP, HILLS -> hills++;
                    default -> throw new IllegalStateException("Недоступная клетка в окрестностях " + cell);
                }
            }
        }
        int count = Math.max(1, area.size());
        return new Vicinity(4 * trees >= count || area.stream().anyMatch(controls::contains),
                4 * hills >= count, 4 * plains >= 3 * count);
    }

    private static Set<Cell> nearby(WorldMap map, Cell castle) {
        Set<Cell> front = Set.of(castle, castle.step(Direction.EAST), castle.step(Direction.SOUTH),
                castle.step(Direction.SOUTH_EAST));
        var seen = new HashSet<>(front);
        for (int i = 0; i < 3; i++) {
            var next = new HashSet<Cell>();
            for (Cell current : front) {
                for (Direction step : Direction.values()) {
                    Cell cell = current.step(step);
                    if (seen.add(cell) && passable(map, cell)) {
                        next.add(cell);
                    }
                }
            }
            front = next;
        }
        seen.removeIf(c -> !map.contains(c) || !map.hasGround(c) || map.objectAt(c).isPresent());
        return seen;
    }

    private static boolean passable(WorldMap map, Cell cell) {
        return map.contains(cell) && map.hasGround(cell)
                && map.objectAt(cell).filter(o -> o.type() == Type.CASTLE || o.type() == Type.RUINS).isEmpty();
    }
}
