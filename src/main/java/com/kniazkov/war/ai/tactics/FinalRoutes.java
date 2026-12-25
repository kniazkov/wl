package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.route.RoutePass;
import com.kniazkov.war.ai.route.RouteQuery;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.RouteForecast.Status;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Уточняет только отобранные быстрым поиском варианты, до передачи приказа исполнителю. */
final class FinalRoutes {
    private final Position position;
    private final Map<Key, RouteForecast> cache = new HashMap<>();

    FinalRoutes(Position position) {
        this.position = position;
    }

    Optional<Proposal> refine(Proposal proposal) {
        var group = proposal.group();
        var forecast = route(group, proposal.target());
        if (forecast.status() != Status.REACHED) {
            return Optional.empty();
        }
        if (position.target(proposal.target()) != null && proposal.forces().size() > 1
                && proposal.distance() <= group.points() && !series(proposal)) {
            return Optional.empty();
        }
        // P03 подтверждает путь и готовность серии, но не подменяет стратегический
        // горизонт предложения: он может включать сбор и другие фазы операции.
        return Optional.of(proposal);
    }

    boolean ready(Company group, Cell target) {
        var forecast = route(group, target);
        return forecast.status() == Status.REACHED && forecast.arrival().orElseThrow().round() == 0;
    }

    private boolean series(Proposal proposal) {
        for (var force : proposal.forces()) {
            if (!ready(force, proposal.target())) {
                return false;
            }
        }
        return true;
    }

    private RouteForecast route(Company group, Cell target) {
        var previous = group.order().filter(order -> group.follows(target) && order.goal().pursued().isEmpty())
                .map(order -> order.route().subList(order.cursor(), order.route().size())).orElse(List.of());
        return route(group.origin(), target, group.ids(), previous);
    }

    boolean accepts(Tactics.Action action) {
        // Приказ на сбор может вести только первую часть будущего объединённого отряда.
        if (action.command() instanceof FieldCommand.MoveTo move) {
            var origin = position.view.ownUnit(move.units().iterator().next()).map(view -> view.cell());
            return origin.filter(cell -> route(cell, move.target(), move.units(), List.of()).status() == Status.REACHED)
                    .isPresent();
        }
        if (action.command() instanceof FieldCommand.Continue next) {
            return position.view.ownUnit(next.member()).filter(view -> view.order().isPresent())
                    .filter(view -> {
                        var order = view.order().orElseThrow();
                        var previous = order.route().subList(order.cursor(), order.route().size());
                        return route(view.cell(), order.destination(), order.members(), previous).status()
                                == Status.REACHED;
                    }).isPresent();
        }
        return true;
    }

    private RouteForecast route(Cell origin, Cell target, Set<UnitId> members, List<Cell> previous) {
        var key = new Key(origin, target, members, previous);
        return cache.computeIfAbsent(key, ignored ->
                RoutePass.INSTANCE.analyze(new RouteQuery(position.view, origin, target, members, previous)));
    }

    private record Key(Cell origin, Cell target, Set<UnitId> members, List<Cell> previous) {
    }
}
