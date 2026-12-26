package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import com.kniazkov.war.core.view.RuinsInspectionView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Небоевое прибытие в поле или собственный замок на общей проекции P07. */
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
            arrival(query, board, direct, target).ifPresent(result::add);
        }
        // Сохраняем также разные доступные носители для совместного выбора резервов.
        if (board.cells().stream().flatMap(cell -> board.units(cell).stream())
                .anyMatch(unit -> !unit.type().canJoinGarrison())) {
            new AssaultSea(query.route(), board, origin, target).visitVoyages(false,
                    voyage -> arrival(query, board, voyage, target).ifPresent(result::add));
        }
        knights(query, board, origin, target, result);
        return result.stream().distinct().sorted(ArrivalPlan.ORDER).toList();
    }

    private static boolean valid(ArrivalQuery query) {
        var view = query.view();
        if (!view.map().contains(query.origin()) || !view.map().contains(query.target())
                || query.members().isEmpty() || query.members().size() > UnitStack.FIELD_LIMIT
                || !Collections.disjoint(query.members(), query.excluded())) {
            return false;
        }
        var castle = view.map().objectAt(query.target()).filter(object -> object.type() == MapObject.Type.CASTLE)
                .isPresent();
        if (!safeTarget(query, castle)) {
            return false;
        }
        return query.members().stream().allMatch(id -> view.ownStack(query.origin()).stream()
                .flatMap(stack -> stack.units().stream()).anyMatch(unit -> unit.id().equals(id)
                        && (!castle || unit.type().canJoinGarrison())));
    }

    private static boolean safeTarget(ArrivalQuery query, boolean castle) {
        var view = query.view();
        var owner = view.ownerAt(query.target());
        return owner.filter(side -> side != view.observer()).isEmpty() && (!castle || owner.isPresent())
                && view.ruins(query.target()).filter(ruins -> ruins != RuinsInspectionView.TAKEN).isEmpty();
    }

    private static Optional<ArrivalPlan> arrival(ArrivalQuery query, FleetBoard initial, AssaultVoyage voyage,
                                                  Cell target) {
        var original = query.view().ownStack(target).stream().flatMap(stack -> stack.units().stream())
                .map(Unit::id).toList();
        var actual = new HashSet<>(voyage.board.units(target).stream().map(Unit::id).toList());
        actual.removeAll(original);
        if (!actual.containsAll(query.members()) || !Collections.disjoint(voyage.carriers, query.excluded())
                || voyage.steps.stream().anyMatch(step -> step.action() == Action.ATTACK
                || step.action() == Action.EXPLORE)) {
            return Optional.empty();
        }
        // Рейс P04 может закончиться у мешка; последующие действия без решения игрока
        // недопустимы. Перепроверяем весь маршрут общими правилами перед выдачей.
        var checked = new AssaultVoyage(initial, query.excluded());
        if (!checked.merge(voyage.steps)) {
            return Optional.empty();
        }
        var verified = new HashSet<>(checked.board.units(target).stream().map(Unit::id).toList());
        verified.removeAll(original);
        if (!actual.equals(verified)) {
            return Optional.empty();
        }
        checked.carriers.addAll(voyage.carriers);
        return Optional.of(new ArrivalPlan(checked.round, checked.steps, verified, checked.carriers));
    }

    private static void knights(ArrivalQuery query, FleetBoard board, Cell origin, Cell target,
                                List<ArrivalPlan> result) {
        if (query.members().size() != 1) {
            return;
        }
        var knight = query.members().iterator().next();
        if (!board.unit(knight).type().canCarryBonuses() || !hasTransport(query, board)) {
            return;
        }
        for (var carrier : board.units(origin)) {
            if (availableCarrier(query, carrier, knight)) {
                var request = new KnightJourney(query.view(), knight, carrier.id(), target, 0, query.excluded());
                var routes = AirSeaPass.INSTANCE.analyze(request, board);
                Stream.of(routes.direct(), routes.relay(), routes.prepared()).flatMap(Optional::stream)
                        .map(schedule -> knightArrival(query, board, target, schedule)).flatMap(Optional::stream)
                        .forEach(result::add);
            }
        }
    }

    private static boolean hasTransport(ArrivalQuery query, FleetBoard board) {
        return board.cells().stream().flatMap(cell -> board.units(cell).stream())
                .anyMatch(unit -> !query.excluded().contains(unit.id()) && transport(unit));
    }

    private static boolean transport(Unit unit) {
        return unit.type().canFly() || !unit.type().canJoinGarrison();
    }

    private static boolean availableCarrier(ArrivalQuery query, Unit carrier, UnitId knight) {
        return !query.excluded().contains(carrier.id()) && (carrier.id().equals(knight) || transport(carrier))
                && query.view().ownUnit(carrier.id()).orElseThrow().order()
                .map(order -> order.members().contains(knight)).orElse(true);
    }

    private static Optional<ArrivalPlan> knightArrival(ArrivalQuery query, FleetBoard board, Cell target,
                                                       KnightSchedule schedule) {
        var voyage = new AssaultVoyage(board, query.excluded());
        var steps = schedule.steps().stream().map(step -> new AssaultStep(step.round(), step.from(), step.to(),
                step.members(), step.action(), step.remaining())).toList();
        voyage.carriers.addAll(schedule.carriers());
        return voyage.merge(steps) ? arrival(query, board, voyage, target) : Optional.empty();
    }
}
