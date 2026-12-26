package com.kniazkov.war.ai.series;

import com.kniazkov.war.ai.pass.Pass;
import java.util.Optional;

/** P14: рассчитывает один назначенный порядок условных ударов по одной цели. */
public enum SeriesPass implements Pass<SeriesQuery, Optional<StrikeSeries>> {
    /** Никаких рекурсивных прогнозов чужих решений: только P10 на ветвях данного ответа. */
    INSTANCE;

    @Override
    public Optional<StrikeSeries> analyze(SeriesQuery query) {
        if (!query.position().map().contains(query.target())) {
            return Optional.empty();
        }
        var node = new SeriesBuilder(query).build(query.position(), 0);
        // Если ни в одном исходе второго удара нет, ответ уже представлен одиночным ударом.
        if (!(node instanceof SeriesNode.Attack attack)
                || attack.edges().stream().noneMatch(edge -> edge.next() instanceof SeriesNode.Attack)) {
            return Optional.empty();
        }
        var outcomes = new SeriesMass().outcomes(query.position(), attack);
        return Optional.of(new StrikeSeries(attack, outcomes, SeriesProposal.of(attack, outcomes)));
    }
}
