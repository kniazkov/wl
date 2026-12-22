package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import java.util.OptionalInt;

/**
 * Стоимость обычного шага при неизменном способе движения.
 * Занятость клетки, доступ в замок и состояние руин проверяются отдельно.
 */
public enum MovementProfile {
    /** Обычное движение по суше. */
    LAND,
    /** Лучник быстрее проходит лес. */
    ARCHER,
    /** Орк быстрее проходит холмы и болота. */
    ORC,
    /** Полёт над сушей и водой. */
    FLIGHT,
    /** Плавание по воде, в том числе под мостами. */
    SHIP;

    /**
     * Вычисляет цену входа на свободную клетку. Замок считается своим, руины взятыми.
     * Переход внутри одного замка не требует входа и не оплачивается.
     *
     * @param map общая география
     * @param cell клетка назначения
     * @return цена в очках движения или пустой результат для непроходимой местности
     */
    public OptionalInt entryCost(WorldMap map, Cell cell) {
        Terrain terrain = map.terrain(cell);
        if (this == SHIP) {
            return terrain.water() && map.objectAt(cell).isEmpty() ? OptionalInt.of(1) : OptionalInt.empty();
        }
        if (map.hasRoad(cell)) {
            return OptionalInt.of(1);
        }
        if (this == FLIGHT || map.objectAt(cell).isPresent()) {
            return OptionalInt.of(2);
        }
        return groundCost(terrain);
    }

    private OptionalInt groundCost(Terrain terrain) {
        return switch (terrain) {
            case PLAIN -> OptionalInt.of(2);
            case FOREST -> OptionalInt.of(this == ARCHER ? 3 : 6);
            case HILLS, SWAMP -> OptionalInt.of(this == ORC ? 2 : 4);
            default -> OptionalInt.empty();
        };
    }
}
