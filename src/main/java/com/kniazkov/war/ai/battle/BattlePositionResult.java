package com.kniazkov.war.ai.battle;

import com.kniazkov.war.rules.combat.BattleEstimate;
import java.util.List;

/**
 * Распределение исходов по открытым наблюдениям.
 * @param branches условные ветви P10
 * @param estimate свёртка к средним потерям и вероятности победы
 */
public record BattlePositionResult(List<ObservedOutcome> branches, BattleEstimate estimate) {
    /** Фиксирует результат без сохранения проекции. */
    public BattlePositionResult {
        branches = List.copyOf(branches);
    }
}
