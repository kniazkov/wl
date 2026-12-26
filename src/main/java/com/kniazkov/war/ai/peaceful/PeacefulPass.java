package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.defense.ThreatCandidate;
import com.kniazkov.war.ai.defense.ThreatResult;
import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.map.Cell;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

/** P14: бюджетный генератор небоевых ответов через точный общий replay, без выбора плана. */
public enum PeacefulPass implements Pass<PeacefulQuery, PeacefulResult> {
    /** Чистый вычислительный проход. */
    INSTANCE;

    @Override
    public PeacefulResult analyze(PeacefulQuery query) {
        var catalog = PeacefulCatalogPass.INSTANCE.analyze(query.catalog());
        var context = ActionContext.start(query.catalog().position());
        var threats = query.catalog().threats().stream().map(ThreatResult::candidate).distinct()
                .sorted(ThreatCandidate.ORDER).toList();
        return search(context, catalog, threats, query.budget());
    }

    static PeacefulResult search(ActionContext context, PeacefulCatalog catalog, List<ThreatCandidate> threats,
                                  PeacefulBudget budget) {
        var cells = new HashSet<>(catalog.mandatoryTargets());
        catalog.stacks().forEach(stack -> stack.targets().forEach(target -> cells.add(target.cell())));
        var searches = cells.stream().sorted(Cell.ROW_ORDER)
                .map(cell -> new PeacefulTargetSearch(cell, catalog, context)).toList();
        for (var search : searches) {
            if (search.mandatory()) {
                for (int count = 0; count < budget.mandatoryPerTarget() && search.advance(context, threats); count++) {
                    // Каждая обязательная цель получает собственные попытки независимо от остальных.
                }
            }
        }
        ordinary(context, threats, searches, budget.ordinary());
        return new PeacefulResult(catalog, searches.stream().map(PeacefulTargetSearch::report).toList(),
                omittedTargets(catalog));
    }

    private static void ordinary(ActionContext context, List<ThreatCandidate> threats,
                                 List<PeacefulTargetSearch> searches, int budget) {
        var pending = new ArrayDeque<>(searches.stream().filter(item -> !item.mandatory())
                .sorted(Comparator.comparingInt(PeacefulTargetSearch::priority)
                        .thenComparingInt(PeacefulTargetSearch::distance)
                        .thenComparing(PeacefulTargetSearch::target, Cell.ROW_ORDER)).toList());
        for (int count = 0; count < budget && !pending.isEmpty();) {
            var search = pending.removeFirst();
            if (search.advance(context, threats)) {
                count++;
                pending.addLast(search);
            }
        }
    }

    private static BigInteger omittedTargets(PeacefulCatalog catalog) {
        return catalog.stacks().stream().map(stack -> BigInteger.valueOf(stack.groups().size())
                .add(BigInteger.valueOf(stack.omittedGroups())).multiply(BigInteger.valueOf(stack.omittedTargets())))
                .reduce(BigInteger.ZERO, BigInteger::add);
    }
}
