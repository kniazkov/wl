package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Связывает на одной проекции проверенные участки подготовки, плавания и движения к стене. */
final class AssaultVoyage {
    final FleetBoard board;
    private final Set<UnitId> excluded;
    final List<AssaultStep> steps = new ArrayList<>();
    final Set<UnitId> carriers = new HashSet<>();
    int round;

    AssaultVoyage(FleetBoard board, Set<UnitId> excluded) {
        this.board = board.copy();
        this.excluded = excluded;
    }

    private AssaultVoyage(AssaultVoyage source) {
        board = source.board.copy();
        excluded = source.excluded;
        steps.addAll(source.steps);
        carriers.addAll(source.carriers);
        round = source.round;
    }

    AssaultVoyage copy() {
        return new AssaultVoyage(this);
    }

    boolean travel(Set<UnitId> group, Cell from, Cell target, boolean attack) {
        var route = new TimedWalk(board, new TimedWalk.Request(from, target, group, attack, round, excluded)).search();
        route.ifPresent(walk -> walk.steps().forEach(this::apply));
        return route.isPresent();
    }

    void apply(FerrySchedule ferry) {
        carriers.addAll(ferry.ships());
        for (var step : ferry.steps()) {
            var action = switch (step.kind()) {
                case PREPARE, SAIL -> Action.ENTER;
                case LAND -> Action.LAND;
                case ATTACK_SHORE -> Action.ATTACK;
            };
            apply(new AssaultStep(step.round(), step.from(), step.to(), step.members(), action, step.remaining()));
        }
    }

    boolean merge(List<AssaultStep> concurrent) {
        for (var step : concurrent) {
            advance(step.round());
            if (!Collections.disjoint(step.members(), excluded)
                    || step.members().stream().anyMatch(id -> board.location(id).filter(step.from()::equals).isEmpty())
                    || !supportAvailable(step)) {
                return false;
            }
            var forecast = board.route(step.members(), step.to());
            if (!FleetProjection.ready(forecast) || !forecast.pauses().isEmpty()
                    || forecast.lastStep().orElseThrow().action() != step.action()
                    || !forecast.lastStep().orElseThrow().after().equals(step.after())) {
                return false;
            }
            apply(step);
        }
        return true;
    }

    private void advance(int until) {
        while (round < until) {
            board.refresh();
            round++;
        }
    }

    void apply(AssaultStep step) {
        advance(step.round());
        support(step).ifPresent(carriers::add);
        if (step.action() != Action.ATTACK) {
            board.move(step.from(), step.to(), step.members(), step.after());
        }
        steps.add(step);
    }

    private boolean supportAvailable(AssaultStep step) {
        return step.action() != Action.BOARD && step.action() != Action.LAND || support(step).isPresent();
    }

    private Optional<UnitId> support(AssaultStep step) {
        var site = switch (step.action()) {
            case BOARD -> Optional.of(step.to());
            case LAND -> Optional.of(step.from());
            default -> Optional.<Cell>empty();
        };
        return site.stream().flatMap(cell -> board.units(cell).stream())
                .filter(unit -> !unit.type().canJoinGarrison() && !excluded.contains(unit.id()))
                .map(unit -> unit.id()).min(UnitId::compareTo);
    }

    Optional<AssaultPlan> finish(Set<UnitId> group) {
        if (steps.isEmpty()) {
            return Optional.empty();
        }
        var attack = steps.getLast();
        return attack.action() == Action.ATTACK && attack.members().containsAll(group)
                ? Optional.of(new AssaultPlan(round, attack.from(), steps, carriers)) : Optional.empty();
    }
}
