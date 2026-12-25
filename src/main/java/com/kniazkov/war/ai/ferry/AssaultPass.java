package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.stack.UnitStack;
import java.util.Optional;

/** P07: первый собственный ход, в котором заданный состав может оплатить штурм замка. */
public enum AssaultPass implements Pass<AssaultQuery, AssaultPlans> {
    /** Независимый расчёт без изменения партии и без предположений об исходе боя. */
    INSTANCE;

    @Override
    public AssaultPlans analyze(AssaultQuery query) {
        var board = new FleetBoard(query.view());
        if (!valid(query, board)) {
            return AssaultPlans.empty();
        }
        var origin = board.site(query.origin());
        var target = board.site(query.target());
        if (query.moment() == AssaultQuery.Moment.FULL_TURN) {
            board.refresh();
        }
        var direct = direct(query, board, origin, target);
        if (direct.filter(plan -> plan.round() == 0).isPresent()) {
            // Относительно начала отсчёта быстрее нулевого хода атаковать невозможно.
            return new AssaultPlans(direct, Optional.empty(), Optional.empty());
        }
        boolean ships = board.cells().stream().flatMap(cell -> board.units(cell).stream())
                .anyMatch(unit -> !unit.type().canJoinGarrison());
        var sea = ships ? new AssaultSea(query, board, origin, target).best() : Optional.<AssaultPlan>empty();
        var knight = new AssaultKnight(query, board, origin, target).best();
        return new AssaultPlans(direct, sea, knight);
    }

    private static Optional<AssaultPlan> direct(AssaultQuery query, FleetBoard board, Cell origin, Cell target) {
        var voyage = new AssaultVoyage(board, query.excluded());
        return voyage.travel(query.members(), origin, target, true) ? voyage.finish(query.members()) : Optional.empty();
    }

    private static boolean valid(AssaultQuery query, FleetBoard board) {
        var map = board.map();
        return map.contains(query.origin()) && map.contains(query.target()) && !query.members().isEmpty()
                && query.members().size() <= UnitStack.FIELD_LIMIT
                && map.objectAt(query.target()).filter(object -> object.type() == MapObject.Type.CASTLE).isPresent()
                && query.view().castle(query.target()).isPresent()
                && board.units(query.origin()).stream().filter(unit -> query.members().contains(unit.id())).count()
                == query.members().size();
    }
}
