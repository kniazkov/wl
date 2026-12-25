package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OrderView;
import com.kniazkov.war.rules.movement.RouteForecast.Status;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** P04: сравнивает прямой рейс, готовые встречи и подготовку свободных кораблей. */
public enum FerryPass implements Pass<FerryQuery, FerryPlans> {
    /** Независимый расчёт только по одному снимку своей стороны. */
    INSTANCE;

    @Override
    public FerryPlans analyze(FerryQuery query) {
        return analyze(query, new FleetProjection(query.view(), query.carrier()));
    }

    /** Расчёт рейса P07 после уже спрогнозированной посадки. */
    FerryPlans analyze(FerryQuery query, FleetProjection start) {
        if (!valid(query, start)) {
            return FerryPlans.empty();
        }
        var direct = new DirectVoyage(query);
        var from = start.location(query.carrier());
        var departing = start.copy();
        if (query.departureRound() == 1) {
            departing.advance();
        }
        var baseline = direct.complete(departing.copy(), query.carrier());
        if (from.equals(query.berth()) || query.cargo().size() == UnitStack.FIELD_LIMIT - 1) {
            return new FerryPlans(baseline, Optional.empty(), Optional.empty());
        }
        var route = departing.route(direct.loaded(query.carrier()), query.berth());
        if (route.status() != Status.REACHED || FleetProjection.ready(route)) {
            return new FerryPlans(baseline, Optional.empty(), Optional.empty());
        }
        var path = new ArrayList<Cell>();
        path.add(from);
        path.addAll(route.path());
        var spare = available(query, start.board);
        if (spare.isEmpty()) {
            return new FerryPlans(baseline, Optional.empty(), Optional.empty());
        }
        var chain = new ChainVoyage(query, path, spare);
        return new FerryPlans(baseline, chain.sail(departing.copy()), chain.sail(chain.prepare(start)));
    }

    private static boolean valid(FerryQuery query, FleetProjection state) {
        if (!validQuery(query)) {
            return false;
        }
        var source = state.board.location(query.carrier());
        if (source.isEmpty() || !query.view().map().waterway(source.orElseThrow())
                || state.board.unit(query.carrier()).type().canJoinGarrison()) {
            return false;
        }
        var units = state.board.units(source.orElseThrow()).stream()
                .filter(unit -> unit.type().canJoinGarrison() && query.cargo().contains(unit.id())).toList();
        return units.size() == query.cargo().size() && state.board.adjacent(query.berth(), query.bank());
    }

    private static boolean validQuery(FerryQuery query) {
        var map = query.view().map();
        return map.contains(query.berth()) && map.contains(query.bank()) && map.waterway(query.berth())
                && map.hasGround(query.bank()) && !query.cargo().isEmpty()
                && query.cargo().size() < UnitStack.FIELD_LIMIT;
    }

    private static List<UnitId> available(FerryQuery query, FleetBoard board) {
        var result = new ArrayList<UnitId>();
        var view = query.view();
        for (var cell : board.cells()) {
            var stack = board.units(cell);
            if (view.map().waterway(cell) && stack.stream().noneMatch(unit -> unit.type().canJoinGarrison())
                    && !boarding(view, cell)) {
                stack.stream().map(Unit::id).filter(id -> !query.excluded().contains(id))
                        .filter(id -> view.ownUnit(id).orElseThrow().order().isEmpty()).forEach(result::add);
            }
        }
        result.sort(Comparator.naturalOrder());
        return List.copyOf(result);
    }

    private static boolean boarding(Inspection view, Cell cell) {
        return view.ownOrders().stream().map(OrderView::order)
                .anyMatch(order -> order.destination().equals(cell)
                        && (order.goal().kind() == Kind.BOARD || order.goal().kind() == Kind.APPROACH));
    }
}
