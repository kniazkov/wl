package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.pass.Pass;
import java.util.ArrayDeque;
import java.util.List;

/** P14: единый ненормированный наступательный набор, без совместных ударов по разным целям. */
public enum OffensePass implements Pass<OffenseQuery, OffenseResult> {
    /** Чистый проход глубины один. */
    INSTANCE;

    /** Ограничение длины потенциальной условной серии; пропуск более длинных явно отмечен. */
    public static final int MAX_WAVES = 3;

    @Override
    public OffenseResult analyze(OffenseQuery query) {
        var position = query.position();
        var singles = SingleOffensePass.INSTANCE.analyze(new SingleOffenseQuery(position, query.singles()));
        var catalog = OffensiveCatalogPass.INSTANCE.analyze(position);
        var searches = singles.targets().stream().map(strikes -> new SeriesTargetSearch(strikes, catalog, position))
                .toList();
        var checks = new SeriesChecks(ActionContext.start(position));
        for (var search : searches) {
            if (search.required()) {
                for (int count = 0; count < query.series().mandatoryPerTarget() && search.advance(checks); count++) {
                    // Эта квота не зависит ни от обычных серий, ни от одиночных ударов.
                }
            }
        }
        ordinary(searches, checks, query.series().ordinary());
        return new OffenseResult(singles, searches.stream().map(SeriesTargetSearch::result).toList());
    }

    private static void ordinary(List<SeriesTargetSearch> searches, SeriesChecks checks, int budget) {
        var pending = new ArrayDeque<>(searches.stream().filter(search -> !search.required()).toList());
        for (int count = 0; count < budget && !pending.isEmpty();) {
            var search = pending.removeFirst();
            if (search.advance(checks)) {
                count++;
                pending.addLast(search);
            }
        }
    }
}
