package com.kniazkov.war.ai.offense;

/**
 * Квоты дорогих проверок кандидатов, независимые от окончательного числа ответов P14.
 * @param ordinary общая квота обычных целей
 * @param mandatoryPerTarget отдельная квота каждого потенциально обязательного замка
 */
public record OffensiveBudget(int ordinary, int mandatoryPerTarget) {
    /** Начальный бюджет перебора; не лимит окончательного отбора трёх ответов. */
    public static final OffensiveBudget DEFAULT = new OffensiveBudget(32, 32);

    /** Обязательная цель всегда получает собственную ненулевую квоту. */
    public OffensiveBudget {
        if (ordinary < 0 || mandatoryPerTarget < 1) {
            throw new IllegalArgumentException("Недопустимые квоты наступления");
        }
    }
}
