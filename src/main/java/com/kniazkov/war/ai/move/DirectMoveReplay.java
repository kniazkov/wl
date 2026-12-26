package com.kniazkov.war.ai.move;

import com.kniazkov.war.ai.approach.ApproachStep;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.RouteGroup;
import com.kniazkov.war.rules.movement.RouteSchedule;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Повторяет маршрут P03 по изменяющейся расстановке с автоматическими эффектами каждой клетки. */
final class DirectMoveReplay {
    private PresumedPosition position;
    private final Set<FighterRef> members;
    private final Set<UnitId> ids;
    private final List<ApproachStep> steps = new ArrayList<>();

    DirectMoveReplay(PresumedPosition position, Set<FighterRef> members) {
        this.position = position;
        this.members = members;
        ids = members.stream().map(ref -> position.roster().local(ref).orElseThrow())
                .collect(Collectors.toUnmodifiableSet());
    }

    Optional<PresumedMove> replay(Cell from, RouteForecast route) {
        var current = from;
        for (var raw : route.path()) {
            var next = position.site(raw);
            if (!step(current, next)) {
                return Optional.empty();
            }
            current = next;
        }
        // Общий прогноз и воспроизведение должны дать одни и те же индивидуальные остатки.
        var balances = route.lastStep().orElseThrow().after();
        if (members.stream().anyMatch(ref -> {
            var unit = position.roster().fighter(ref).orElseThrow().model();
            return unit.remainingMovement() != balances.get(unit.id());
        })) {
            return Optional.empty();
        }
        return Optional.of(new PresumedMove(position, steps, members));
    }

    private boolean step(Cell from, Cell to) {
        var board = position.board();
        var units = board.units(from).stream().filter(unit -> ids.contains(unit.id())).toList();
        if (units.size() != ids.size() || !board.adjacent(from, to)) {
            return false;
        }
        var forecast = new RouteSchedule(new RouteGroup(board, position.actor(), from, units))
                .forecast(to, List.of());
        if (!DirectMovePass.enter(forecast)) {
            return false;
        }
        var balances = forecast.lastStep().orElseThrow().after();
        var placed = units.stream().map(unit -> new PlacedFighter(unit.withRemainingMovement(
                balances.get(unit.id())), to)).toList();
        position = position.arrive(placed, forecast.path());
        var remaining = balances.entrySet().stream().collect(Collectors.toUnmodifiableMap(
                item -> position.roster().reference(item.getKey()).orElseThrow(), java.util.Map.Entry::getValue));
        steps.add(new ApproachStep(from, to, RouteForecast.Action.ENTER, forecast.path(), remaining));
        return true;
    }
}
