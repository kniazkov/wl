package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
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

    static final int IMPASSABLE = -1;

    /**
     * Выбирает собственный способ движения воина без бонусов и перевозки.
     * @param types каталог правил
     * @param type тип воина
     * @return профиль для одиночного движения
     */
    public static MovementProfile of(UnitCatalog types, UnitType type) {
        if (type == types.ship()) {
            return SHIP;
        }
        if (type.canFly()) {
            return FLIGHT;
        }
        if (type == types.archer()) {
            return ARCHER;
        }
        return type == types.orc() ? ORC : LAND;
    }

    /**
     * Вычисляет цену входа на свободную клетку. Замок считается своим, руины взятыми.
     * Переход внутри одного замка не требует входа и не оплачивается.
     *
     * @param map общая география
     * @param cell клетка назначения
     * @return цена в очках движения или пустой результат для непроходимой местности
     */
    public OptionalInt entryCost(WorldMap map, Cell cell) {
        int price = entryPrice(map, cell);
        return price == IMPASSABLE ? OptionalInt.empty() : OptionalInt.of(price);
    }

    // Все допустимые цены строго положительны (1, 2, 3, 4, 6).
    // Отрицательное значение обозначает только непроходимость, не расход очков.
    int entryPrice(WorldMap map, Cell cell) {
        if (this == SHIP) {
            return map.waterway(cell) ? 1 : IMPASSABLE;
        }
        Terrain terrain = map.terrain(cell);
        if (map.hasRoad(cell)) {
            return 1;
        }
        if (this == FLIGHT || map.objectAt(cell).isPresent()) {
            return 2;
        }
        return groundPrice(terrain);
    }

    private int groundPrice(Terrain terrain) {
        return switch (terrain) {
            case PLAIN -> 2;
            case FOREST -> this == ARCHER ? 3 : 6;
            case HILLS, SWAMP -> this == ORC ? 2 : 4;
            default -> IMPASSABLE;
        };
    }
}
