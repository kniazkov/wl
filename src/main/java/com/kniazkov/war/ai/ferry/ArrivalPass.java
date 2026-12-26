package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Доставляет подкрепление в собственный замок на общей проекции P07. */
public enum ArrivalPass implements Pass<ArrivalQuery, List<ArrivalPlan>> {
    /** Независимый расчёт нескольких способов прибытия. */
    INSTANCE;

    @Override
    public List<ArrivalPlan> analyze(ArrivalQuery query) {
        if (!valid(query)) {
            return List.of();
        }
        var board = new FleetBoard(query.view());
        var origin = board.site(query.origin());
        var target = board.site(query.target());
        if (origin.equals(target)) {
            return List.of();
        }
        if (query.moment() == AssaultQuery.Moment.FULL_TURN) {
            board.refresh();
        }
        var direct = new AssaultVoyage(board, query.excluded());
        var result = new ArrayList<ArrivalPlan>();
        if (direct.travel(query.members(), origin, target, false)) {
            arrival(query, direct, target).ifPresent(result::add);
        }
        // Сохраняем также разные доступные носители для совместного выбора резервов.
        if (board.cells().stream().flatMap(cell -> board.units(cell).stream())
                .anyMatch(unit -> !unit.type().canJoinGarrison())) {
            new AssaultSea(query.route(), board, origin, target).visitVoyages(false,
                    voyage -> arrival(query, voyage, target).ifPresent(result::add));
        }
        knights(query, board, origin, target, result);
        return result.stream().distinct().sorted(ArrivalPlan.ORDER).toList();
    }

    private static boolean valid(ArrivalQuery query) {
        var view = query.view();
        return view.map().contains(query.origin()) && view.map().contains(query.target())
                && view.map().objectAt(query.target()).filter(object -> object.type() == MapObject.Type.CASTLE)
                .isPresent() && view.ownerAt(query.target()).filter(owner -> owner == view.observer()).isPresent()
                && !query.members().isEmpty() && query.members().size() <= UnitStack.FIELD_LIMIT
                && query.members().stream().allMatch(id -> view.ownStack(query.origin()).stream()
                .flatMap(stack -> stack.units().stream()).anyMatch(unit ->
                        unit.id().equals(id) && unit.type().canJoinGarrison()));
    }

    private static Optional<ArrivalPlan> arrival(ArrivalQuery query, AssaultVoyage voyage, Cell target) {
        var original = query.view().ownStack(target).stream().flatMap(stack -> stack.units().stream())
                .map(Unit::id).toList();
        var actual = new HashSet<>(voyage.board.units(target).stream().map(Unit::id).toList());
        actual.removeAll(original);
        return actual.containsAll(query.members()) && voyage.steps.stream().noneMatch(step ->
                step.action() == Action.ATTACK || step.action() == Action.EXPLORE)
                ? Optional.of(new ArrivalPlan(voyage.round, voyage.steps, actual, voyage.carriers))
                : Optional.empty();
    }

    private static void knights(ArrivalQuery query, FleetBoard board, Cell origin, Cell target,
                                List<ArrivalPlan> result) {
        if (query.members().size() != 1) {
            return;
        }
        var knight = query.members().iterator().next();
        if (!board.unit(knight).type().canCarryBonuses()) {
            return;
        }
        for (var carrier : board.units(origin)) {
            if (!query.excluded().contains(carrier.id()) && (carrier.type().canFly()
                    || !carrier.type().canJoinGarrison())) {
                var request = new KnightJourney(query.view(), knight, carrier.id(), target, 0, query.excluded());
                var routes = AirSeaPass.INSTANCE.analyze(request, board);
                Stream.of(routes.direct(), routes.relay(), routes.prepared()).flatMap(Optional::stream)
                        .map(schedule -> knightArrival(query, board, target, schedule)).flatMap(Optional::stream)
                        .forEach(result::add);
            }
        }
    }

    private static Optional<ArrivalPlan> knightArrival(ArrivalQuery query, FleetBoard board, Cell target,
                                                       KnightSchedule schedule) {
        var voyage = new AssaultVoyage(board, query.excluded());
        var steps = schedule.steps().stream().map(step -> new AssaultStep(step.round(), step.from(), step.to(),
                step.members(), step.action(), step.remaining())).toList();
        voyage.carriers.addAll(schedule.carriers());
        return voyage.merge(steps) ? arrival(query, voyage, target) : Optional.empty();
    }
}
