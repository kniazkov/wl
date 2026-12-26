package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.MovementAllowance;
import com.kniazkov.war.rules.movement.RouteBoard;
import com.kniazkov.war.rules.movement.RouteGroup;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Один законный удар по заданной позиции, до расхода очков движения.
 * @param board доступная неизменяемая позиция
 * @param attacker владелец приказа
 * @param origin исходный стек
 * @param selected выбранные бойцы
 * @param target цель и её укрепления
 */
public record BattleScenario(RouteBoard board, Side attacker, Cell origin, Set<UnitId> selected,
                             BattleTarget target) {
    /** Фиксирует выбор и проверяет возможность атаки по общим правилам движения. */
    public BattleScenario {
        Objects.requireNonNull(board, "board");
        Objects.requireNonNull(attacker, "attacker");
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(target, "target");
        var ids = Set.copyOf(selected);
        selected = ids;
        if (ids.isEmpty() || selected.size() > UnitStack.FIELD_LIMIT || !board.map().contains(origin)
                || !board.map().contains(target.cell()) || !board.adjacent(origin, target.cell())) {
            throw new IllegalArgumentException("Нужен допустимый отряд и соседняя цель");
        }
        var units = board.units(origin).stream().filter(unit -> ids.contains(unit.id())).toList();
        if (units.size() != ids.size() || units.stream().anyMatch(unit -> unit.owner() != attacker)
                || !legal(new RouteGroup(board, attacker, origin, units), target)) {
            throw new IllegalArgumentException("Отряд не может атаковать");
        }
    }

    private static boolean legal(RouteGroup group, BattleTarget target) {
        var board = group.board();
        var cell = target.cell();
        return group.ready() && group.canAttack(cell) && group.mayLeave(!board.map().waterway(cell))
                && board.hostile(cell, group.side()) && target.owner() != group.side()
                && board.castle(cell) == target.walls().isPresent()
                && (board.castle(cell) || !board.units(cell).isEmpty())
                && board.units(cell).stream().allMatch(unit -> unit.owner() == target.owner());
    }

    List<Unit> attackers() {
        return board.units(origin).stream().filter(unit -> selected.contains(unit.id()))
                .map(unit -> unit.withRemainingMovement(unit.remainingMovement() - MovementAllowance.ACTION_COST))
                .toList();
    }

    List<Unit> defenders() {
        return board.units(target.cell());
    }

    boolean ground() {
        return board.map().hasGround(target.cell());
    }
}
