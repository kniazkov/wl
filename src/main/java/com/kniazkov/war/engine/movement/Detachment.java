package com.kniazkov.war.engine.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.March;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.movement.MovementAllowance;
import com.kniazkov.war.rules.movement.RouteGroup;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Состав одного действия в порядке стека.
 * @param board текущая позиция
 * @param side владелец
 * @param origin исходное место
 * @param ids участники приказа
 * @param units те же участники в порядке строя
 */
public record Detachment(Board board, Side side, Cell origin, Set<UnitId> ids, List<Unit> units) {
    /** Фиксирует состав до начала движения. */
    public Detachment {
        ids = Set.copyOf(ids);
        units = List.copyOf(units);
    }

    /**
     * Проверяет принадлежность всех участников одному стеку.
     * @param world позиция
     * @param side отправитель
     * @param ids выделение
     * @return отряд, если выбор допустим целиком
     */
    public static Optional<Detachment> select(WorldState world, Side side, Set<UnitId> ids) {
        var board = new Board(world);
        return new March(world).origin(side, ids).map(site -> new Detachment(board, side, site, ids,
                board.units(site).stream().filter(unit -> ids.contains(unit.id())).toList()));
    }

    /** {@return общая проверка движения выбранной группы} */
    public RouteGroup routeGroup() {
        return new RouteGroup(board, side, origin, units);
    }

    /** {@return есть ли среди выбранных корабль} */
    public boolean sailing() {
        return routeGroup().sailing();
    }

    /** {@return выбран ли рыцарь} */
    public boolean knight() {
        return routeGroup().knight();
    }

    /** {@return хватает ли каждому двух очков для совместного действия} */
    public boolean ready() {
        return routeGroup().ready();
    }

    /** {@return хватает ли отряду собственной опоры на исходной клетке} */
    public boolean mobile() {
        return routeGroup().mobile();
    }

    /**
     * Проверяет опору оставшихся.
     * @param shipsStay остаются ли корабли при атаке с воды
     * @return безопасно ли отделение группы
     */
    public boolean mayLeave(boolean shipsStay) {
        return routeGroup().mayLeave(shipsStay);
    }

    /**
     * Проверяет доступность места нападения.
     * @param target цель
     * @return допустим ли штурм
     */
    public boolean canAttack(Cell target) {
        return routeGroup().canAttack(target);
    }

    /** {@return позиция после списания двух очков за действие} */
    public WorldState pay() {
        var next = board.world();
        for (var unit : units) {
            next = next.withRemainingMovement(unit.id(), unit.remainingMovement() - MovementAllowance.ACTION_COST);
        }
        return next;
    }
}
