package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.turn.Computation;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.MovementAllowance;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Рабочая проекция маршрута рыцаря; не сохраняется в партии и не меняет исходный снимок. */
final class KnightProjection {
    final FleetBoard board;
    final UnitId knight;
    final List<KnightStep> steps = new ArrayList<>();
    final Set<UnitId> carriers = new HashSet<>();
    int round;

    KnightProjection(KnightJourney query) {
        this(query, new FleetBoard(query.view()));
    }

    KnightProjection(KnightJourney query, FleetBoard initial) {
        board = initial.copy();
        knight = query.knight();
        carriers.add(query.carrier());
    }

    private KnightProjection(KnightProjection source) {
        board = source.board.copy();
        knight = source.knight;
        steps.addAll(source.steps);
        carriers.addAll(source.carriers);
        round = source.round;
    }

    KnightProjection copy() {
        return new KnightProjection(this);
    }

    Cell location(UnitId unit) {
        return board.location(unit).orElseThrow();
    }

    Set<UnitId> minimal(UnitId carrier) {
        return carrier.equals(knight) ? Set.of(knight) : Set.of(knight, carrier);
    }

    boolean ship(UnitId unit) {
        return !board.unit(unit).type().canJoinGarrison();
    }

    List<Set<UnitId>> groups(UnitId carrier) {
        var minimal = minimal(carrier);
        if (!ship(carrier)) {
            return List.of(minimal);
        }
        // Если корабль последний, берём также пассажиров, которым негде остаться.
        var cargo = new HashSet<>(minimal);
        board.units(location(carrier)).stream().filter(unit -> unit.type().canJoinGarrison()
                && !unit.type().canFly()).forEach(unit -> cargo.add(unit.id()));
        return cargo.equals(minimal) ? List.of(minimal) : List.of(minimal, Set.copyOf(cargo));
    }

    RouteForecast route(Set<UnitId> group, Cell target) {
        return board.route(group, target);
    }

    boolean move(UnitId carrier, Set<UnitId> group, Cell target, boolean prep, boolean terminal) {
        return applyReady(carrier, group, target, prep, terminal, route(group, target));
    }

    // Допустимо только сразу после расчёта этого же запроса на неизменённой проекции.
    boolean applyReady(UnitId carrier, Set<UnitId> group, Cell target, boolean prep, boolean terminal,
                       RouteForecast route) {
        Computation.checkpoint();
        if (!FleetProjection.ready(route) || route.pauses().stream().anyMatch(pause -> !pause.cell().equals(target))) {
            return false;
        }
        var last = route.lastStep().orElseThrow();
        boolean encounter = last.action() == Action.ATTACK || last.action() == Action.EXPLORE;
        if (encounter && !terminal) {
            return false;
        }
        var from = location(group.stream().min(UnitId::compareTo).orElseThrow());
        if (!encounter) {
            board.move(from, target, group, last.after());
        }
        var left = board.units(from).stream().filter(unit -> !group.contains(unit.id())).toList();
        steps.add(new KnightStep(round, carrier, prep, from, target, group, route.path(), last.action(),
                last.after(), left, encounter ? List.of() : board.units(target)));
        carriers.add(carrier);
        return true;
    }

    void advance() {
        board.refresh();
        round++;
    }

    KnightSchedule finish(Set<UnitId> group) {
        var last = steps.isEmpty() ? null : steps.getLast();
        boolean attack = last != null && (last.action() == Action.ATTACK || last.action() == Action.EXPLORE);
        boolean ready = attack || group.stream().allMatch(id ->
                board.unit(id).remainingMovement() >= MovementAllowance.ACTION_COST);
        return new KnightSchedule(steps, round, ready, carriers);
    }
}
