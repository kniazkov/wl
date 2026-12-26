package com.kniazkov.war.ai.approach;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteGroup;
import com.kniazkov.war.rules.movement.TravelParty;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Расход очков промежуточного шага уже назначенного обычного приказа P03. */
final class OrdinaryReplay {
    private OrdinaryReplay() {
    }

    static Optional<Map<UnitId, Integer>> points(RouteGroup group, Cell to) {
        var board = group.board();
        // Промежуточный шаг длинного приказа остаётся ENTER, даже если отдельный
        // щелчок по соседней клетке с корабля создал бы LAND.
        if (!safe(group, to)) {
            return Optional.empty();
        }
        var party = new TravelParty(board.catalog(), group.units());
        return party.step(board.map(), to, party.initial(), board.units(group.origin()))
                .filter(step -> !step.nextRound()).map(step -> balances(group.units(), step.remaining()));
    }

    private static boolean safe(RouteGroup group, Cell to) {
        var board = group.board();
        return !board.hostile(to, group.side()) && !board.guarded(to) && group.mobile() && group.mayLeave(false)
                && board.fits(to, group.units().size()) && board.supports(to, group.units())
                && !board.pickup(to, group.side(), group.units());
    }

    private static Map<UnitId, Integer> balances(List<Unit> units, List<Integer> points) {
        var result = new HashMap<UnitId, Integer>();
        for (int i = 0; i < units.size(); i++) {
            result.put(units.get(i).id(), points.get(i));
        }
        return Map.copyOf(result);
    }
}
