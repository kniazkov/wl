package com.kniazkov.war.ai.peaceful;

/**
 * Лимит точных replay, не окончательный размер модели ответов P14.
 * @param ordinary суммарная квота обычных целей
 * @param mandatoryPerTarget независимая квота каждой обязательной цели
 */
public record PeacefulBudget(int ordinary, int mandatoryPerTarget) {
    /** Начальные независимые квоты дорогих переходов. */
    public static final PeacefulBudget DEFAULT = new PeacefulBudget(32, 32);

    /** Обязательные цели не расходуют обычную квоту и не лишаются собственной. */
    public PeacefulBudget {
        if (ordinary < 0 || mandatoryPerTarget < 1) {
            throw new IllegalArgumentException("Недопустимые квоты небоевых ответов");
        }
    }
}
