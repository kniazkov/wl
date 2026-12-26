package com.kniazkov.war.ai.composition;

import com.kniazkov.war.ai.series.SeriesNode;
import com.kniazkov.war.ai.series.SeriesPass;
import com.kniazkov.war.ai.series.SeriesQuery;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Один независимый условный ответ серией по той же цели.
 * @param target цель всей серии
 * @param waves порядок проверяемых составов
 */
public record SeriesAction(Cell target, List<Set<FighterRef>> waves) implements ResponseAction {
    /** Фиксирует порядок попыток. */
    public SeriesAction {
        waves = waves.stream().map(Set::copyOf).toList();
    }

    @Override
    public ActionEvaluation evaluate(ActionContext context) {
        var series = SeriesPass.INSTANCE.analyze(new SeriesQuery(context.position(), target, waves,
                context.reserved()));
        if (series.isEmpty()) {
            return new ActionEvaluation.Rejected(ActionStatus.IMPOSSIBLE);
        }
        var value = series.orElseThrow();
        var branches = new ArrayList<ActionBranch>();
        visit(value.root(), BigDecimal.ONE, Set.of(), branches);
        return new ActionEvaluation.Available(value.proposal(), branches);
    }

    private static void visit(SeriesNode node, BigDecimal mass, Set<FighterRef> used, List<ActionBranch> branches) {
        if (node instanceof SeriesNode.Stop stop) {
            branches.add(new ActionBranch(stop.position(), mass, used, CashEffect.NONE));
            return;
        }
        var attack = (SeriesNode.Attack) node;
        var next = new HashSet<>(used);
        next.addAll(attack.strike().proposal().plan().steps().getFirst().members());
        for (var edge : attack.edges()) {
            visit(edge.next(), mass.multiply(edge.outcome().value().probability()), next, branches);
        }
    }
}
