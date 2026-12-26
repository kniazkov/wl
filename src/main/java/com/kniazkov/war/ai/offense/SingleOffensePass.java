package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.PresumedStrengthPass;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.List;

/** P14: ограниченный генератор одиночных ударов без нормировки, серий и повторного P14. */
public enum SingleOffensePass implements Pass<SingleOffenseQuery, SingleOffenseResult> {
    /** Чистый проход по предполагаемой позиции. */
    INSTANCE;

    @Override
    public SingleOffenseResult analyze(SingleOffenseQuery query) {
        var position = query.position();
        var catalog = OffensiveCatalogPass.INSTANCE.analyze(position);
        var searches = catalog.targets().stream().map(target -> new TargetSearch(target, catalog)).toList();
        for (var search : searches) {
            if (search.required()) {
                for (int count = 0; count < query.budget().mandatoryPerTarget() && search.advance(position); count++) {
                    // У каждого потенциально обязательного замка собственная квота.
                }
            }
        }
        ordinary(position, searches, query.budget().ordinary());
        return new SingleOffenseResult(PresumedStrengthPass.INSTANCE.analyze(position),
                searches.stream().map(TargetSearch::result).toList());
    }

    private static void ordinary(PresumedPosition position, List<TargetSearch> searches, int budget) {
        var pending = new ArrayDeque<>(searches.stream().filter(search -> !search.required())
                .sorted(Comparator.comparingInt(TargetSearch::distance)).toList());
        for (int count = 0; count < budget && !pending.isEmpty();) {
            var search = pending.removeFirst();
            if (search.advance(position)) {
                count++;
                pending.addLast(search);
            }
        }
    }
}
