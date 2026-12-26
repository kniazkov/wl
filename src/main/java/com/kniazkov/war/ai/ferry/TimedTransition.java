package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import com.kniazkov.war.rules.movement.RouteForecast.Status;
import com.kniazkov.war.rules.movement.RouteGroup;
import com.kniazkov.war.rules.movement.RouteSchedule;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Одна общая проверка соседнего действия для маршрута и точного расчёта срока. */
final class TimedTransition {
    private TimedTransition() {
    }

    static Optional<RouteForecast> forecast(WalkBoard position, Cell to, boolean attack, Set<UnitId> excluded) {
        var group = new RouteGroup(position, position.board().side(), position.current(), position.members());
        var result = new RouteSchedule(group).forecast(to, List.of());
        if (result.status() != Status.REACHED || !result.pauses().isEmpty()) {
            return Optional.empty();
        }
        var action = result.lastStep().orElseThrow().action();
        if (!allowed(position, to, attack, action, excluded)) {
            return Optional.empty();
        }
        return Optional.of(result);
    }

    private static boolean allowed(WalkBoard position, Cell to, boolean attack, Action action, Set<UnitId> excluded) {
        if (attack) {
            return action == Action.ATTACK;
        }
        if (action == Action.BOARD) {
            return availableShip(position.board(), to, excluded);
        }
        return action == Action.ENTER
                || action == Action.LAND && availableShip(position.board(), position.current(), excluded);
    }

    private static boolean availableShip(FleetBoard board, Cell cell, Set<UnitId> excluded) {
        return board.units(cell).stream().anyMatch(unit -> !unit.type().canJoinGarrison()
                && !excluded.contains(unit.id()));
    }
}
