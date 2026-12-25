package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import com.kniazkov.war.rules.movement.RouteForecast.Status;
import com.kniazkov.war.rules.movement.RouteGroup;
import com.kniazkov.war.rules.movement.RouteSchedule;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

/** Рабочая копия одной альтернативы P04; не изменяет позицию партии. */
final class FleetProjection {
    final FleetBoard board;
    final List<FerryStep> steps = new ArrayList<>();
    final Set<UnitId> ships = new HashSet<>();
    int round;

    FleetProjection(Inspection view, UnitId carrier) {
        board = new FleetBoard(view);
        ships.add(carrier);
    }

    private FleetProjection(FleetProjection source) {
        board = source.board.copy();
        steps.addAll(source.steps);
        ships.addAll(source.ships);
        round = source.round;
    }

    FleetProjection copy() {
        return new FleetProjection(this);
    }

    Cell location(UnitId unit) {
        return board.location(unit).orElseThrow();
    }

    int points(UnitId unit) {
        return board.unit(unit).remainingMovement();
    }

    RouteForecast route(Set<UnitId> ids, Cell target) {
        var from = location(ids.stream().min(UnitId::compareTo).orElseThrow());
        var units = board.units(from).stream().filter(unit -> ids.contains(unit.id())).toList();
        if (units.size() != ids.size()) {
            return RouteForecast.unreachable();
        }
        return new RouteSchedule(new RouteGroup(board, board.side(), from, units)).forecast(target, List.of());
    }

    static boolean ready(RouteForecast route) {
        return route.status() == Status.REACHED && route.arrival().orElseThrow().round() == 0;
    }

    boolean move(FerryStep.Kind kind, UnitId ship, Set<UnitId> ids, Cell target) {
        var route = route(ids, target);
        if (!ready(route) || route.pauses().stream().anyMatch(pause -> !pause.cell().equals(target))) {
            return false;
        }
        var last = route.lastStep().orElseThrow();
        if (!matches(kind, last.action())) {
            return false;
        }
        var from = location(ids.stream().min(UnitId::compareTo).orElseThrow());
        boolean attack = last.action() == Action.ATTACK;
        if (attack) {
            kind = FerryStep.Kind.ATTACK_SHORE;
        } else {
            board.move(from, target, ids, last.after());
        }
        var stack = attack ? List.<Unit>of() : board.units(target);
        int limit = board.castle(target) ? UnitStack.CASTLE_LIMIT : UnitStack.FIELD_LIMIT;
        var seats = attack ? OptionalInt.empty() : OptionalInt.of(limit - stack.size());
        steps.add(new FerryStep(kind, round, ship, from, target, ids, route.path(), stack, last.after(), seats));
        ships.add(ship);
        return true;
    }

    private static boolean matches(FerryStep.Kind kind, Action action) {
        return switch (kind) {
            case PREPARE, SAIL -> action == Action.ENTER;
            case LAND, ATTACK_SHORE -> action == Action.LAND || action == Action.ATTACK;
        };
    }

    void advance() {
        board.refresh();
        round++;
    }

    FerrySchedule finish(int berthRound) {
        return new FerrySchedule(steps, berthRound, round, ships);
    }
}
