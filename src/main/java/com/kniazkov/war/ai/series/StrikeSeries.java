package com.kniazkov.war.ai.series;

import com.kniazkov.war.ai.response.ResponseProposal;
import java.util.List;

/**
 * Один условный ответ с серией ударов, не отдельные независимые ответы на каждую попытку.
 * @param root дерево решений
 * @param outcomes объединённые конечные расстановки
 * @param proposal одно каноническое предложение P14
 */
public record StrikeSeries(SeriesNode.Attack root, List<SeriesOutcome> outcomes, ResponseProposal proposal) {
    /** Сохраняет конечные ветви отдельно от свёртки материальных исходов P14. */
    public StrikeSeries {
        outcomes = List.copyOf(outcomes);
    }
}
