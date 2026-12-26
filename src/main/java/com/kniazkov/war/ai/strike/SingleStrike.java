package com.kniazkov.war.ai.strike;

import com.kniazkov.war.ai.approach.PresumedApproach;
import com.kniazkov.war.ai.response.ResponseProposal;
import java.util.List;

/**
 * Один условный ответ с полными ветвями для последующего анализа, без выбора следующей операции.
 * @param approach проверенные подготовительные команды и место удара
 * @param branches все точные модельные исходы этого удара
 * @param proposal канонический ответ P14 для нормировки и сопоставления с P02
 */
public record SingleStrike(PresumedApproach approach, List<StrikeBranch> branches, ResponseProposal proposal) {
    /** Сохраняет ветви даже при совпадении их материальных оценок. */
    public SingleStrike {
        branches = List.copyOf(branches);
    }
}
