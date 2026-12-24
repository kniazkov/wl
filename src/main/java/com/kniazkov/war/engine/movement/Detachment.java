package com.kniazkov.war.engine.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.March;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.movement.StackSupport;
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

    /** {@return есть ли среди выбранных корабль} */
    public boolean sailing() {
        return units.stream().anyMatch(unit -> !unit.type().canJoinGarrison());
    }

    /** {@return выбран ли рыцарь} */
    public boolean knight() {
        return units.stream().anyMatch(unit -> unit.type().canCarryBonuses());
    }

    /** {@return хватает ли каждому двух очков для совместного действия} */
    public boolean ready() {
        return units.stream().allMatch(unit -> unit.remainingMovement() >= 2);
    }

    /** {@return хватает ли отряду собственной опоры на исходной клетке} */
    public boolean mobile() {
        return supported(units);
    }

    /**
     * Проверяет опору оставшихся с учётом особенностей высадки.
     * @param shipsStay останутся ли на месте участвующие в атаке корабли
     * @return безопасно ли отделение группы для остальных
     */
    public boolean mayLeave(boolean shipsStay) {
        var remaining = board.units(origin).stream()
                .filter(unit -> !ids.contains(unit.id()) || shipsStay && !unit.type().canJoinGarrison()).toList();
        return supported(remaining);
    }

    private boolean supported(List<Unit> group) {
        var world = board.world();
        return StackSupport.INSTANCE.unsupported(world.map(), world.rules().units(), origin, group).isEmpty();
    }

    /**
     * Отличает штурм берега от обычного занятия клетки.
     * @param target цель
     * @return можно ли занять место противника или атаковать берег с воды
     */
    public boolean canAttack(Cell target) {
        var world = board.world();
        if (!mobile() && !board.ship(origin, side)) {
            return false;
        }
        if (sailing()) {
            return world.map().waterway(target) || world.map().hasGround(target);
        }
        return StackSupport.INSTANCE.unsupported(world.map(), world.rules().units(), target, units).isEmpty();
    }

    /** {@return позиция после списания двух очков за действие} */
    public WorldState pay() {
        var next = board.world();
        for (var unit : units) {
            next = next.withRemainingMovement(unit.id(), unit.remainingMovement() - 2);
        }
        return next;
    }
}
