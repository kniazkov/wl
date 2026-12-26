package com.kniazkov.war.ai.move;

import com.kniazkov.war.ai.composition.ActionStatus;
import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.RouteGroup;
import com.kniazkov.war.rules.movement.RouteSchedule;
import java.util.List;

/** Прямое небоевое перемещение по общим правилам P03 без планирования пересадок. */
public enum DirectMovePass implements Pass<MoveQuery, MoveResult> {
    /** Выполняет только условный расчёт. */
    INSTANCE;

    @Override
    public MoveResult analyze(MoveQuery query) {
        var position = query.position();
        var board = position.board();
        if (!position.map().contains(query.origin()) || !position.map().contains(query.target())) {
            return MoveResult.rejected(ActionStatus.IMPOSSIBLE);
        }
        var from = position.site(query.origin());
        var to = position.site(query.target());
        if (from.equals(to) || board.hostile(to, position.actor()) || board.guarded(to)
                || MovementSelection.origin(position, query.members(), query.excluded())
                .filter(from::equals).isEmpty()) {
            return MoveResult.rejected(ActionStatus.IMPOSSIBLE);
        }
        if (!board.fits(to, query.members().size())) {
            return MoveResult.rejected(ActionStatus.IMPOSSIBLE);
        }
        var units = position.roster().stack(from).stream()
                .filter(fighter -> query.members().contains(fighter.reference()))
                .map(fighter -> fighter.model()).toList();
        var forecast = new RouteSchedule(new RouteGroup(board, position.actor(), from, units)).forecast(to, List.of());
        if (!enter(forecast)) {
            // Отсутствие прямого пути может быть временным, требовать перевозчика
            // или решения у мешка. Без доказательства не называем его невозможным вообще.
            return MoveResult.rejected(ActionStatus.UNKNOWN);
        }
        return new DirectMoveReplay(position, query.members()).replay(from, forecast).map(MoveResult::available)
                .orElseGet(() -> MoveResult.rejected(ActionStatus.UNKNOWN));
    }

    static boolean enter(RouteForecast forecast) {
        return forecast.status() == RouteForecast.Status.REACHED && forecast.pauses().isEmpty()
                && forecast.arrival().orElseThrow().round() == 0
                && forecast.lastStep().orElseThrow().action() == RouteForecast.Action.ENTER;
    }
}
