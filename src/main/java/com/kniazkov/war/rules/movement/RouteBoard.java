package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.IndexedGeometry;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.map.WorldMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Общие сведения для расчёта пути и исполнения. Для ИИ предоставляются только открытые факты.
 */
public interface RouteBoard {
    /** {@return общая карта} */
    WorldMap map();

    /** {@return каталог войск действующих правил} */
    UnitCatalog catalog();

    /**
     * Предоставляет индекс, только если вид карты использует его точную канонизацию и границы замка.
     * По умолчанию сохраняется общий расчёт через site и castle.
     * @return неизменяемый индекс именно этой карты или пустой результат
     */
    default Optional<IndexedGeometry> canonicalGeometry() {
        return Optional.empty();
    }

    /**
     * Предоставляет локальный рабочий пул только для явно владеющей им проекции.
     * @return пул временных массивов или обычное отдельное выделение
     */
    default Optional<UniformWorkspacePool> uniformWorkspaces() {
        return Optional.empty();
    }

    /**
     * Проверяет, доступен ли стороне справочник.
     * @param side наблюдатель
     * @return доступность справочника
     */
    boolean library(Side side);

    /**
     * Проверяет общедоступный значок мешка.
     * @param cell место мешка
     * @return есть ли вещи
     */
    boolean bagPresent(Cell cell);

    /**
     * Проверяет необходимость остановки при появлении своего рыцаря у видимого мешка.
     * @param cell место прибытия
     * @param side сторона
     * @param arriving прибывающие воины
     * @return требуется ли возобновляемая пауза для подбора
     */
    default boolean pickup(Cell cell, Side side, List<Unit> arriving) {
        return bagPresent(cell) && !guarded(cell)
                && (arriving.stream().anyMatch(unit -> unit.owner() == side && unit.type().canCarryBonuses())
                || units(cell).stream().anyMatch(unit -> unit.owner() == side && unit.type().canCarryBonuses()));
    }

    /**
     * Приводит клетки гарнизона к общему ключу.
     * @param cell клетка на карте
     * @return место стека
     */
    default Cell site(Cell cell) {
        return map().objectAt(cell).map(MapObject::origin).orElse(cell);
    }

    /**
     * Перечисляет соседей от левого верхнего угла против часовой стрелки.
     * @param site место отряда
     * @return соседние клетки с учётом размеров замка
     */
    default Iterable<Cell> neighbors(Cell site) {
        var map = map();
        if (castle(site)) {
            return map.ring(map.objectAt(site).orElseThrow(), 1);
        }
        var result = new ArrayList<Cell>(8);
        for (var direction : List.of(Direction.NORTH_WEST, Direction.WEST, Direction.SOUTH_WEST,
                Direction.SOUTH, Direction.SOUTH_EAST, Direction.EAST, Direction.NORTH_EAST, Direction.NORTH)) {
            var cell = site.step(direction);
            if (map.contains(cell)) {
                result.add(cell);
            }
        }
        return result;
    }

    /**
     * Проверяет соседство с любой частью замка.
     * @param from начало
     * @param to цель
     * @return доступен ли прямой шаг по геометрии
     */
    default boolean adjacent(Cell from, Cell to) {
        for (var cell : neighbors(from)) {
            if (site(cell).equals(to)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Проверяет границы замка.
     * @param cell место
     * @return находится ли здесь замок
     */
    default boolean castle(Cell cell) {
        return map().objectAt(cell).filter(object -> object.type() == MapObject.Type.CASTLE).isPresent();
    }

    /**
     * Проверяет, осталась ли охрана в руинах.
     * @param cell место
     * @return требуется ли поединок с защитником руин
     */
    boolean guarded(Cell cell);

    /**
     * Учитывает как гарнизон, так и принадлежность пустого замка.
     * @param cell место
     * @param side владелец приказа
     * @return требуется ли отдельное решение о бое или захвате
     */
    boolean hostile(Cell cell, Side side);

    /**
     * Проверяет вместимость целиком для выбранного отряда.
     * @param cell место прибытия
     * @param count размер прибывающей группы
     * @return хватает ли свободных мест всем
     */
    default boolean fits(Cell cell, int count) {
        int limit = castle(cell) ? UnitStack.CASTLE_LIMIT : UnitStack.FIELD_LIMIT;
        return count + occupied(cell) <= limit;
    }

    /**
     * Восстанавливает боевой порядок по номерам воинов.
     * @param cell место
     * @return воины в порядке стека
     */
    List<Unit> units(Cell cell);

    /**
     * Возвращает число воинов в стеке, не раскрывая характеристики противника.
     * @param cell место стека
     * @return численность
     */
    default int occupied(Cell cell) {
        return units(cell).size();
    }

    /**
     * Учитывает опору для объединённого стека ещё до ухода с исходной клетки.
     * @param cell место встречи
     * @param arriving прибывающий отряд
     * @return может ли весь стек оставаться здесь
     */
    default boolean supports(Cell cell, List<Unit> arriving) {
        if (map().hasGround(cell)) {
            return true;
        }
        return StackSupport.INSTANCE.supported(map(), catalog(), cell, units(cell), arriving);
    }

    /**
     * Проверяет возможность посадки с берега.
     * @param cell место
     * @param side сторона
     * @return есть ли свой корабль на открытой воде
     */
    default boolean ship(Cell cell, Side side) {
        return !map().hasGround(cell) && map().waterway(cell)
                && units(cell).stream().anyMatch(unit -> unit.owner() == side && !unit.type().canJoinGarrison());
    }
}
