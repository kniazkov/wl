package com.kniazkov.war.core.setup.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Выходы к воде у стен замков. В снимке остаются только клетки первого кольца выбранного водоёма.
 */
final class ShipExits {
    private final Map<Cell, List<Cell>> exits;

    ShipExits(WorldMap map, Map<Cell, Cell> outlets) {
        var bodies = new WaterBodies(map);
        var result = new HashMap<Cell, List<Cell>>();
        for (MapObject castle : map.objects(MapObject.Type.CASTLE)) {
            var coast = new ArrayList<Cell>();
            for (Cell cell : map.ring(castle, 1)) {
                if (map.waterway(cell)) {
                    coast.add(cell);
                }
            }
            result.put(castle.origin(), select(bodies, coast, outlets.get(castle.origin())));
        }
        if (!result.keySet().containsAll(outlets.keySet())) {
            throw new IllegalStateException("Выход к воде указан для отсутствующего замка");
        }
        exits = Map.copyOf(result);
    }

    List<Cell> at(Cell origin) {
        return exits.get(origin);
    }

    private static List<Cell> select(WaterBodies bodies, List<Cell> coast, Cell outlet) {
        if (outlet != null && !coast.contains(outlet)) {
            throw new IllegalStateException("Нет выхода к воде у стены замка " + outlet);
        }
        if (coast.size() < 2) {
            return List.copyOf(coast);
        }
        int label = bodies.label(outlet == null ? coast.getFirst() : outlet);
        List<Cell> selected = coast.stream().filter(cell -> bodies.label(cell) == label).toList();
        if (outlet == null && selected.size() != coast.size()) {
            return List.of();
        }
        return selected;
    }
}
