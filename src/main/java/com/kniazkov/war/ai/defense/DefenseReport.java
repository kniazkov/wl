package com.kniazkov.war.ai.defense;

import java.util.List;

/**
 * Возможные подкрепления и исходные гарнизоны на сроки штурмов.
 * @param baseline вариант без передвижения резервов
 * @param options допустимые и отклонённые кандидаты; не складываются без совместной проверки
 */
public record DefenseReport(DefenseVariant baseline, List<Reinforcement> options) {
    /** Фиксирует независимые предложения. */
    public DefenseReport {
        options = List.copyOf(options);
    }
}
