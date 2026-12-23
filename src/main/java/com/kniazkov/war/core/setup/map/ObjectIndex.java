package com.kniazkov.war.core.setup.map;

import com.kniazkov.war.core.map.MapObject;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Группирует объекты при создании снимка. Порядок размещения в построителе не влияет на результат.
 */
final class ObjectIndex {
    private final Map<MapObject.Type, List<MapObject>> byType;

    ObjectIndex(Grid grid, MapObject[] objects) {
        var groups = new EnumMap<MapObject.Type, List<MapObject>>(MapObject.Type.class);
        for (MapObject.Type type : MapObject.Type.values()) {
            groups.put(type, new ArrayList<>());
        }
        for (int index = 0; index < objects.length; index++) {
            MapObject object = objects[index];
            if (object != null && grid.index(object.origin()) == index) {
                groups.get(object.type()).add(object);
            }
        }
        groups.replaceAll((type, group) -> List.copyOf(group));
        byType = Map.copyOf(groups);
    }

    List<MapObject> objects(MapObject.Type type) {
        return byType.get(Objects.requireNonNull(type, "type"));
    }
}
