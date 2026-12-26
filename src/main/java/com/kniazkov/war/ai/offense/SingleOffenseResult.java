package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.composition.StrikeAction;
import com.kniazkov.war.ai.projection.PresumedStrength;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import java.util.List;
import java.util.TreeMap;

/**
 * Ненормированные одиночные ответы и границы их перебора.
 * @param strength общая оценка S из P12 для будущего сравнения
 * @param targets результаты по всем открытым целям
 */
public record SingleOffenseResult(PresumedStrength strength, List<TargetStrikes> targets) {
    /** Фиксирует отчёт; окончательные сравнения с общей базой выполняются после остальных категорий. */
    public SingleOffenseResult {
        targets = List.copyOf(targets);
    }

    /** {@return канонические предложения без повторов по выполненному плану} */
    public List<ResponseProposal> proposals() {
        return canonical().stream().map(item -> item.proposal().orElseThrow()).toList();
    }

    /** {@return соответствующие дескрипторы для независимой повторной проверки каждой ветви} */
    public List<StrikeAction> actions() {
        return canonical().stream().map(StrikeAttempt::action).toList();
    }

    private List<StrikeAttempt> canonical() {
        var result = new TreeMap<ResponsePlan, StrikeAttempt>(ResponsePlan.ORDER);
        for (var target : targets) {
            for (var item : target.attempts()) {
                if (item.proposal().isPresent()) {
                    var proposal = item.proposal().orElseThrow();
                    var old = result.putIfAbsent(proposal.plan(), item);
                    if (old != null && !old.proposal().orElseThrow().evaluation().equals(proposal.evaluation())) {
                        throw new IllegalStateException("Разные исходы одного канонического удара");
                    }
                }
            }
        }
        return List.copyOf(result.values());
    }
}
