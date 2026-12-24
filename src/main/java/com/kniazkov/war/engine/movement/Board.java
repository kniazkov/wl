package com.kniazkov.war.engine.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.movement.StackSupport;
import java.util.ArrayList;
import java.util.List;

/**
 * Граница места, проходимость и вместимость в одной позиции.
 * @param world мир до действия
 */
public record Board(WorldState world) {
    private static final List<Direction> RING = List.of(Direction.NORTH_WEST, Direction.WEST, Direction.SOUTH_WEST,
            Direction.SOUTH, Direction.SOUTH_EAST, Direction.EAST, Direction.NORTH_EAST, Direction.NORTH);

    /**
     * Приводит клетки гарнизона к общему ключу.
     * @param cell клетка на карте
     * @return место стека
     */
    public Cell site(Cell cell) {
        return world.map().objectAt(cell).map(MapObject::origin).orElse(cell);
    }

    /**
     * Перечисляет соседей от левого верхнего угла против часовой стрелки.
     * @param site место отряда
     * @return соседние клетки с учётом размеров замка
     */
    public Iterable<Cell> neighbors(Cell site) {
        var map = world.map();
        if (castle(site)) {
            return map.ring(map.objectAt(site).orElseThrow(), 1);
        }
        var result = new ArrayList<Cell>(8);
        for (var direction : RING) {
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
    public boolean adjacent(Cell from, Cell to) {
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
    public boolean castle(Cell cell) {
        return world.map().objectAt(cell).filter(object -> object.type() == MapObject.Type.CASTLE).isPresent();
    }

    /**
     * Проверяет, осталась ли охрана в руинах.
     * @param cell место
     * @return требуется ли поединок с защитником руин
     */
    public boolean guarded(Cell cell) {
        return world.ruins().specs().containsKey(cell) && !world.ruins().taken().contains(cell);
    }

    /**
     * Учитывает как гарнизон, так и принадлежность пустого замка.
     * @param cell место
     * @param side владелец приказа
     * @return требуется ли отдельное решение о бое или захвате
     */
    public boolean hostile(Cell cell, Side side) {
        return world.troops().ownerAt(cell).filter(owner -> owner != side).isPresent();
    }

    /**
     * Проверяет вместимость целиком для выбранного отряда.
     * @param cell место прибытия
     * @param count размер прибывающей группы
     * @return хватает ли свободных мест всем
     */
    public boolean fits(Cell cell, int count) {
        int limit = castle(cell) ? UnitStack.CASTLE_LIMIT : UnitStack.FIELD_LIMIT;
        return count + world.troops().stackAt(cell).map(stack -> stack.members().size()).orElse(0) <= limit;
    }

    /**
     * Восстанавливает боевой порядок по номерам воинов.
     * @param cell место
     * @return воины в порядке стека
     */
    public List<Unit> units(Cell cell) {
        return world.troops().stackAt(cell).stream().flatMap(stack -> stack.members().stream())
                .map(id -> world.unit(id).orElseThrow()).toList();
    }

    /**
     * Учитывает опору для объединённого стека ещё до ухода с исходной клетки.
     * @param cell место встречи
     * @param arriving прибывающий отряд
     * @return может ли весь стек оставаться здесь
     */
    public boolean supports(Cell cell, List<Unit> arriving) {
        if (world.map().hasGround(cell)) {
            return true;
        }
        var combined = new ArrayList<>(units(cell));
        combined.addAll(arriving);
        return StackSupport.INSTANCE.unsupported(world.map(), world.rules().units(), cell, combined).isEmpty();
    }

    /**
     * Проверяет возможность посадки с берега.
     * @param cell место
     * @param side сторона
     * @return есть ли свой корабль на открытой воде
     */
    public boolean ship(Cell cell, Side side) {
        return !world.map().hasGround(cell) && world.map().waterway(cell)
                && units(cell).stream().anyMatch(unit -> unit.owner() == side && !unit.type().canJoinGarrison());
    }
}
