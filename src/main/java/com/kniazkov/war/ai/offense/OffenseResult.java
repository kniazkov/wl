package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.composition.ResponseAction;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Весь ненормированный наступательный набор P14.
 * @param singles одиночные предложения, S и их границы поиска
 * @param series границы и предложения серий по целям
 */
public record OffenseResult(SingleOffenseResult singles, List<TargetSeries> series) {
    /** Фиксирует обе части целиком. */
    public OffenseResult {
        series = List.copyOf(series);
    }

    /** {@return канонические предложения одиночных ударов и серий без нормировки} */
    public List<ResponseProposal> proposals() {
        return canonical().stream().map(Entry::proposal).toList();
    }

    /** {@return соответствующие переисполняемые дескрипторы для следующего прохода совместимости} */
    public List<ResponseAction> actions() {
        return canonical().stream().map(Entry::action).toList();
    }

    private List<Entry> canonical() {
        var entries = new ArrayList<Entry>();
        var actions = singles.actions();
        var proposals = singles.proposals();
        for (int i = 0; i < actions.size(); i++) {
            entries.add(new Entry(actions.get(i), proposals.get(i)));
        }
        series.stream().flatMap(item -> item.attempts().stream()).filter(item -> item.proposal().isPresent())
                .forEach(item -> entries.add(new Entry(item.action(), item.proposal().orElseThrow())));
        var unique = new TreeMap<ResponsePlan, Entry>(ResponsePlan.ORDER);
        for (var entry : entries) {
            var previous = unique.putIfAbsent(entry.proposal().plan(), entry);
            if (previous != null && !previous.proposal().evaluation().equals(entry.proposal().evaluation())) {
                throw new IllegalStateException("Разные исходы канонического плана");
            }
        }
        return List.copyOf(unique.values());
    }

    private record Entry(ResponseAction action, ResponseProposal proposal) {
    }
}
