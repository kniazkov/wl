package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/** P07: первый собственный ход, в котором заданный состав может оплатить удар по замку или вражескому стеку. */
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
        return alternatives(query, board, origin, target, direct);
    }

    /**
     * Вычисляет точный срок для каждой цели с одним прямым поиском для заданного состава.
     * @param query независимые цели одного наблюдателя
     * @return сроки по исходным клеткам целей, включая отсутствие пути
     */
    public Map<Cell, OptionalInt> times(AssaultTimesQuery query) {
        return new AssaultTimes(query).analyze();
    }

    /**
     * Ускоряет независимые цели в одном неизменяемом осмотре, сохраняя прежний расчёт.
     * Вызывающий владеет исполнителем до конца оценки; обычный API остаётся последовательным.
     * @param query независимые цели неизменяемой позиции
     * @param pool ограниченный исполнитель этой оценки
     * @return точные сроки по исходным клеткам
     */
    public Map<Cell, OptionalInt> times(AssaultTimesQuery query, AlternativePool pool) {
        return new AssaultTimes(query, pool.workers()).analyze(Optional.of(pool));
    }

    static AssaultPlans alternatives(AssaultQuery query, FleetBoard board, Cell origin, Cell target,
                                     Optional<AssaultPlan> direct) {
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

    static boolean valid(AssaultQuery query, FleetBoard board) {
        var map = board.map();
        return map.contains(query.origin()) && map.contains(query.target()) && !query.members().isEmpty()
                && query.members().size() <= UnitStack.FIELD_LIMIT
                && board.hostile(query.target(), board.side())
                && (query.view().castle(query.target()).isPresent() || query.view().stack(query.target()).isPresent())
                && board.units(query.origin()).stream().filter(unit -> query.members().contains(unit.id())).count()
                == query.members().size();
    }
}
