package com.kniazkov.war.ai.approach;

import com.kniazkov.war.ai.ferry.AssaultPlan;
import com.kniazkov.war.ai.ferry.AssaultStep;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import com.kniazkov.war.rules.movement.RouteGroup;
import com.kniazkov.war.rules.movement.RouteSchedule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Повторно проверяет общий маршрут на полной условной расстановке, а не доверяет расписанию на слово. */
final class ApproachReplay {
    private final ApproachQuery query;
    private final Set<UnitId> excluded;
    private final List<ApproachStep> steps = new ArrayList<>();
    private final Set<UnitId> carriers = new HashSet<>();
    private PresumedPosition position;

    ApproachReplay(ApproachQuery query, Set<UnitId> excluded) {
        this.query = query;
        this.excluded = excluded;
        position = query.position();
    }

    Optional<PresumedApproach> replay(AssaultPlan plan) {
        if (plan.steps().isEmpty() || !Collections.disjoint(plan.carriers(), excluded)) {
            return Optional.empty();
        }
        carriers.addAll(plan.carriers());
        for (var step : plan.steps().subList(0, plan.steps().size() - 1)) {
            if (step.action() == Action.ATTACK || step.action() == Action.EXPLORE || !move(step)) {
                return Optional.empty();
            }
        }
        var last = plan.steps().getLast();
        return attack(last) ? Optional.of(new PresumedApproach(position, steps, references(carriers)))
                : Optional.empty();
    }

    private Optional<RouteForecast> route(AssaultStep step) {
        var board = position.board();
        var group = board.units(step.from()).stream().filter(unit -> step.members().contains(unit.id())).toList();
        if (step.round() != 0 || group.size() != step.members().size()
                || group.stream().anyMatch(unit -> unit.owner() != position.actor())
                || !Collections.disjoint(step.members(), excluded)) {
            return Optional.empty();
        }
        var selected = new RouteGroup(board, position.actor(), step.from(), group);
        if (!availableSupport(selected, step)) {
            return Optional.empty();
        }
        var route = new RouteSchedule(selected).forecast(step.to(), List.of());
        return matches(route, step) ? Optional.of(route) : Optional.empty();
    }

    private static boolean matches(RouteForecast route, AssaultStep step) {
        return route.status() == RouteForecast.Status.REACHED && route.pauses().isEmpty()
                && route.arrival().orElseThrow().round() == 0
                && route.lastStep().orElseThrow().action() == step.action()
                && route.lastStep().orElseThrow().after().equals(step.after());
    }


    private boolean availableSupport(RouteGroup group, AssaultStep step) {
        // Даже неподвижный корабль, к которому садятся или с которого сходят, должен быть свободен.
        var cell = step.action() == Action.BOARD ? Optional.of(step.to())
                : step.action() == Action.LAND || step.action() == Action.ATTACK && !group.mobile()
                ? Optional.of(step.from()) : Optional.<Cell>empty();
        if (cell.isEmpty()) {
            return true;
        }
        var ship = group.board().units(cell.orElseThrow()).stream()
                .filter(unit -> unit.owner() == position.actor() && !unit.type().canJoinGarrison())
                .map(unit -> unit.id()).filter(id -> !excluded.contains(id)).min(UnitId::compareTo);
        ship.ifPresent(carriers::add);
        return ship.isPresent();
    }

    private boolean move(AssaultStep step) {
        var route = route(step);
        if (route.isEmpty()) {
            return false;
        }
        var placements = position.board().units(step.from()).stream()
                .filter(unit -> step.members().contains(unit.id()))
                .map(unit -> new PlacedFighter(unit.withRemainingMovement(step.after().get(unit.id())), step.to()))
                .toList();
        position = position.advance(ProjectionDelta.movement(placements));
        record(step, route.orElseThrow());
        return true;
    }

    private boolean attack(AssaultStep step) {
        if (step.action() != Action.ATTACK || !step.to().equals(position.site(query.target()))
                || !references(step.members()).containsAll(query.members())) {
            return false;
        }
        var route = route(step);
        if (route.isEmpty() || !route.orElseThrow().arrival().orElseThrow().cell().equals(step.from())) {
            return false;
        }
        try {
            // Общие правила боя дополнительно проверяют соседство, опору, состав и оплату.
            position.battle(step.from(), references(step.members()), step.to());
        } catch (IllegalArgumentException ex) {
            return false;
        }
        record(step, route.orElseThrow());
        return true;
    }

    private void record(AssaultStep step, RouteForecast route) {
        var remaining = step.after().entrySet().stream().collect(Collectors.toUnmodifiableMap(
                entry -> position.roster().reference(entry.getKey()).orElseThrow(), Map.Entry::getValue));
        steps.add(new ApproachStep(step.from(), step.to(), step.action(), route.path(), remaining));
    }

    private Set<FighterRef> references(Set<UnitId> ids) {
        return ids.stream().map(id -> position.roster().reference(id).orElseThrow())
                .collect(Collectors.toUnmodifiableSet());
    }
}
