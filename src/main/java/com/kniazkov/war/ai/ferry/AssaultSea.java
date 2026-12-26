package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** Альтернативы P07 с посадкой, проверенным рейсом P04 и последующим подходом к замку. */
final class AssaultSea {
    private final AssaultQuery query;
    private final FleetBoard board;
    private final Cell target;
    private final Cell origin;
    private final DistanceAtlas atlas;

    AssaultSea(AssaultQuery query, FleetBoard board, Cell origin, Cell target) {
        this.query = query;
        this.board = board;
        this.origin = origin;
        this.target = target;
        atlas = new DistanceAtlas(board.map(), 1);
    }

    Optional<AssaultPlan> best() {
        var plans = new ArrayList<AssaultPlan>();
        visitVoyages(true, voyage -> voyage.finish(query.members()).ifPresent(plans::add));
        return plans.stream().min(AssaultPlan.ORDER);
    }

    void visitVoyages(boolean attack, Consumer<AssaultVoyage> plans) {
        if (query.members().size() >= UnitStack.FIELD_LIMIT || query.members().stream().anyMatch(id ->
                !board.unit(id).type().canJoinGarrison())) {
            return;
        }
        for (var cell : board.cells()) {
            for (var unit : board.units(cell)) {
                if (!unit.type().canJoinGarrison() && free(unit.id(), cell)) {
                    pickup(unit.id(), cell).forEach(voyage -> delivery(voyage, unit.id(), plans, attack));
                }
            }
        }
    }

    private boolean free(UnitId ship, Cell cell) {
        if (query.excluded().contains(ship) || !board.map().waterway(cell)) {
            return false;
        }
        if (cell.equals(origin)) {
            return true;
        }
        return query.view().ownUnit(ship).orElseThrow().order().isEmpty()
                && query.view().ownOrders().stream().noneMatch(entry -> entry.order().destination().equals(cell)
                && (entry.order().goal().kind() == Kind.BOARD || entry.order().goal().kind() == Kind.APPROACH));
    }

    private List<AssaultVoyage> pickup(UnitId ship, Cell berth) {
        var start = new AssaultVoyage(board, query.excluded());
        if (origin.equals(berth)) {
            return List.of(start);
        }
        if (!board.map().hasGround(origin)) {
            return List.of();
        }
        var result = new ArrayList<AssaultVoyage>();
        embark(start.copy(), berth).ifPresent(result::add);
        var route = atlas.ferry(board, board.side(), berth, 0).to(origin);
        route.filter(crossing -> !crossing.berth().equals(berth)).ifPresent(crossing -> {
            var landing = new Landing(crossing.berth(), crossing.bank());
            parallel(ship, berth, landing).ifPresent(result::add);
            if (start.travel(Set.of(ship), berth, crossing.berth(), false)) {
                embark(start, crossing.berth()).ifPresent(result::add);
            }
        });
        return result;
    }

    private Optional<AssaultVoyage> parallel(UnitId ship, Cell from, Landing landing) {
        var sail = new TimedWalk(board, new TimedWalk.Request(from, landing.berth(), Set.of(ship),
                false, 0, query.excluded())).search();
        var walk = new TimedWalk(board, new TimedWalk.Request(origin, landing.bank(), query.members(),
                false, 0, query.excluded())).search();
        if (sail.isEmpty() || walk.isEmpty()) {
            return Optional.empty();
        }
        var steps = Stream.concat(sail.orElseThrow().steps().stream(), walk.orElseThrow().steps().stream())
                .sorted(Comparator.comparingInt(AssaultStep::round)).toList();
        var voyage = new AssaultVoyage(board, query.excluded());
        // Сроки двух независимых подходов ещё не доказывают совместимость: повторно
        // проверяем каждое действие в общей временной линии и только потом назначаем посадку.
        if (!voyage.merge(steps) || !voyage.travel(query.members(), landing.bank(), landing.berth(), false)) {
            return Optional.empty();
        }
        return Optional.of(voyage);
    }

    private Optional<AssaultVoyage> embark(AssaultVoyage voyage, Cell berth) {
        return voyage.travel(query.members(), origin, berth, false) ? Optional.of(voyage) : Optional.empty();
    }

    private void delivery(AssaultVoyage voyage, UnitId ship, Consumer<AssaultVoyage> plans, boolean attack) {
        var from = voyage.board.location(ship).orElseThrow();
        if (!attack && voyage.board.map().waterway(target) && !voyage.board.map().hasGround(target)) {
            sailToWater(voyage, ship, from, plans);
            return;
        }
        for (var landing : landings(voyage.board, from)) {
            var request = new FerryQuery(query.view(), ship, query.members(), landing.berth(), landing.bank(),
                    0, query.excluded());
            var routes = FerryPass.INSTANCE.analyze(request, new FleetProjection(voyage.board, ship, voyage.round));
            Stream.of(routes.direct(), routes.chain(), routes.prepared()).flatMap(Optional::stream)
                    .forEach(route -> complete(voyage, route, plans, attack));
        }
    }

    private void sailToWater(AssaultVoyage start, UnitId ship, Cell from, Consumer<AssaultVoyage> plans) {
        var group = new HashSet<>(query.members());
        group.add(ship);
        var choices = new ArrayList<Set<UnitId>>();
        choices.add(Set.copyOf(group));
        // При выходе последнего корабля берём также пассажиров, которым не на чем остаться.
        start.board.units(from).stream().filter(unit -> unit.type().canJoinGarrison() && !unit.type().canFly())
                .forEach(unit -> group.add(unit.id()));
        if (group.size() <= UnitStack.FIELD_LIMIT && !choices.contains(group)
                && group.stream().noneMatch(query.excluded()::contains)) {
            choices.add(Set.copyOf(group));
        }
        for (var members : choices) {
            var voyage = start.copy();
            if (voyage.travel(members, from, target, false)) {
                voyage.carriers.add(ship);
                plans.accept(voyage);
            }
        }
    }

    private void complete(AssaultVoyage start, FerrySchedule route, Consumer<AssaultVoyage> plans, boolean attack) {
        var voyage = start.copy();
        voyage.apply(route);
        var last = voyage.steps.getLast();
        if (last.action() == Action.ATTACK ? attack && last.to().equals(target)
                : voyage.travel(query.members(), last.to(), target, attack)) {
            plans.accept(voyage);
        }
    }

    private List<Landing> landings(FleetBoard actual, Cell from) {
        var result = new LinkedHashSet<Landing>();
        var routes = atlas.ferry(actual, actual.side(), from, query.members().size());
        routes.to(target).ifPresent(route -> result.add(new Landing(route.berth(), route.bank())));
        for (var near : actual.neighbors(target)) {
            if (actual.map().waterway(near)) {
                result.add(new Landing(near, target));
            } else {
                routes.to(near).ifPresent(route -> result.add(new Landing(route.berth(), route.bank())));
            }
        }
        return List.copyOf(result);
    }

    private record Landing(Cell berth, Cell bank) {
    }
}
