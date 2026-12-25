package com.kniazkov.war.ai.route;

import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.RouteGroup;
import com.kniazkov.war.rules.movement.RouteSchedule;

/** P03: уточняет путь отряда по общим с исполнителем правилам, не обращаясь к скрытой позиции. */
public enum RoutePass implements Pass<RouteQuery, RouteForecast> {
    /** Чистый проход для любого числа независимых запросов. */
    INSTANCE;

    @Override
    public RouteForecast analyze(RouteQuery query) {
        var board = new ObservedBoard(query.view());
        if (!board.map().contains(query.origin()) || !board.map().contains(query.target())
                || query.members().isEmpty() || query.members().size() > UnitStack.FIELD_LIMIT) {
            return RouteForecast.unreachable();
        }
        var origin = board.site(query.origin());
        var units = board.units(origin).stream().filter(unit -> query.members().contains(unit.id())).toList();
        if (units.size() != query.members().size()) {
            return RouteForecast.unreachable();
        }
        var group = new RouteGroup(board, query.view().observer(), origin, units);
        return new RouteSchedule(group).forecast(board.site(query.target()), query.previous());
    }
}
