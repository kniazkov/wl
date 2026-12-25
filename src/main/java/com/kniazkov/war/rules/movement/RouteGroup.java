package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import java.util.List;

/**
 * Выбранная часть стека для общих правил маршрута.
 * @param board доступные сведения о карте
 * @param side цвет действующей стороны
 * @param origin место стека
 * @param units выбранные воины в порядке строя
 */
public record RouteGroup(RouteBoard board, Side side, Cell origin, List<Unit> units) {
    /** Фиксирует состав выбранной группы. */
    public RouteGroup {
        units = List.copyOf(units);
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
        return units.stream().allMatch(unit -> unit.remainingMovement() >= MovementAllowance.ACTION_COST);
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
                .filter(unit -> !selected(unit) || shipsStay && !unit.type().canJoinGarrison()).toList();
        return supported(remaining);
    }

    private boolean selected(Unit unit) {
        return units.stream().anyMatch(item -> item.id().equals(unit.id()));
    }

    private boolean supported(List<Unit> group) {
        return StackSupport.INSTANCE.unsupported(board.map(), board.catalog(), origin, group).isEmpty();
    }

    /**
     * Отличает штурм берега от обычного занятия клетки.
     * @param target цель
     * @return можно ли занять место противника или атаковать берег с воды
     */
    public boolean canAttack(Cell target) {
        if (!mobile() && !board.ship(origin, side)) {
            return false;
        }
        if (sailing()) {
            return board.map().waterway(target) || board.map().hasGround(target);
        }
        return StackSupport.INSTANCE.unsupported(board.map(), board.catalog(), target, units).isEmpty();
    }
}
