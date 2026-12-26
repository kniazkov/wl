package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import java.util.ArrayList;
import java.util.List;

/** Проверка опоры оставшихся воинов после потери транспорта или бонуса полёта. */
public enum StackSupport {
    /** Общая проверка для всех позиций и вариантов расчёта. */
    INSTANCE;

    private static final int SHIP = 1;
    private static final int FLIGHT = 1 << 1;
    private static final int FLYER = 1 << 2;
    private static final int KNIGHT = 1 << 3;
    private static final int SEVERAL_KNIGHTS = 1 << 4;
    private static final int WALKING_KNIGHT = 1 << 5;
    private static final int WALKING_OTHER = 1 << 6;

    /**
     * Находит воинов, которые больше не могут оставаться на клетке. Без общего полёта
     * уцелевший летающий спутник может подхватить только единственного рыцаря.
     *
     * @param map география партии
     * @param types типы войск этой версии правил
     * @param cell клетка оставшегося стека
     * @param remaining все воины этого стека после потери
     * @return погибающие воины в порядке строя
     */
    public List<Unit> unsupported(WorldMap map, UnitCatalog types, Cell cell, List<Unit> remaining) {
        if (map.hasGround(cell) || remaining.isEmpty()) {
            return List.of();
        }
        var knight = types.knight();
        int facts = collect(remaining, 0, types.ship(), knight);
        if (supported(map.waterway(cell), facts)) {
            return List.of();
        }
        // Только здесь нужен список конкретных погибших. Порядок и сами воины
        // остаются исходными, включая случай повторно переданного номера.
        boolean carrier = carried(facts);
        var lost = new ArrayList<Unit>();
        for (var unit : remaining) {
            if (!unit.type().canFly() && (!carrier || unit.type() != knight)) {
                lost.add(unit);
            }
        }
        return List.copyOf(lost);
    }

    /**
     * Проверяет весь стек без построения списка возможных погибших.
     * @param map география
     * @param types каталог войск
     * @param cell клетка стека
     * @param units состав стека
     * @return все воины сохраняют опору
     */
    public boolean supported(WorldMap map, UnitCatalog types, Cell cell, List<Unit> units) {
        return supported(map, types, cell, units, List.of());
    }

    /**
     * Проверяет общую опору двух частей стека, не объединяя их во временную коллекцию.
     * @param map география
     * @param types каталог войск
     * @param cell место встречи
     * @param present уже находящиеся здесь воины
     * @param arriving прибывающий состав
     * @return все участники обеих частей сохраняют опору
     */
    public boolean supported(WorldMap map, UnitCatalog types, Cell cell, List<Unit> present, List<Unit> arriving) {
        if (map.hasGround(cell) || present.isEmpty() && arriving.isEmpty()) {
            return true;
        }
        var ship = types.ship();
        var knight = types.knight();
        int facts = collect(present, 0, ship, knight);
        return supported(map.waterway(cell), collect(arriving, facts, ship, knight));
    }

    /**
     * Проверяет самостоятельную опору одного воина.
     * @param map география
     * @param types каталог войск
     * @param cell клетка
     * @param unit воин
     * @return воин сохраняет опору
     */
    public boolean supported(WorldMap map, UnitCatalog types, Cell cell, Unit unit) {
        return map.hasGround(cell) || supported(map.waterway(cell), traits(unit, types.ship(), types.knight()));
    }

    private static int collect(List<Unit> units, int previous, UnitType ship, UnitType knight) {
        int facts = previous;
        for (int index = 0; index < units.size(); index++) {
            int next = traits(units.get(index), ship, knight);
            if ((facts & next & KNIGHT) != 0) {
                facts |= SEVERAL_KNIGHTS;
            }
            facts |= next;
        }
        return facts;
    }

    private static int traits(Unit unit, UnitType ship, UnitType knight) {
        var type = unit.type();
        int facts = type == ship ? SHIP : 0;
        if (unit.bonuses().contains(Bonus.FLIGHT)) {
            facts |= FLIGHT;
        }
        if (type == knight) {
            facts |= KNIGHT;
        }
        return facts | (type.canFly() ? FLYER : type == knight ? WALKING_KNIGHT : WALKING_OTHER);
    }

    private static boolean supported(boolean water, int facts) {
        // Перевозчик на воде и общий полёт дают опору всем. Иначе отдельно
        // движущимся пешим воинам опоры нет; исключение — единственный рыцарь с летуном.
        return water && (facts & SHIP) != 0 || (facts & FLIGHT) != 0
                || (facts & WALKING_OTHER) == 0 && ((facts & WALKING_KNIGHT) == 0 || carried(facts));
    }

    private static boolean carried(int facts) {
        return (facts & (KNIGHT | SEVERAL_KNIGHTS | FLYER)) == (KNIGHT | FLYER);
    }
}
