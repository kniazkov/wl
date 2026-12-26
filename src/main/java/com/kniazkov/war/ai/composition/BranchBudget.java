package com.kniazkov.war.ai.composition;

import java.util.OptionalLong;

/**
 * Казна ветви: неизвестный исходный баланс не заменяем нулём и не тратим недоказанные средства.
 * @param initial известный исходный баланс или отсутствие знания
 * @param change известное изменение с начала ответа
 */
public record BranchBudget(OptionalLong initial, long change) {
    /** Проверяет, что доказанный нижний предел не стал отрицательным. */
    public BranchBudget {
        if (initial.orElse(0) < 0 || Math.addExact(initial.orElse(0), change) < 0) {
            throw new IllegalArgumentException("Отрицательная доступная казна");
        }
    }

    /**
     * Сопоставляет плату с доказанным доступным остатком, не учитывая ещё не полученную награду.
     * @param expense необходимый расход
     * @return возможность оплатить
     */
    public ActionStatus afford(long expense) {
        if (expense < 0) {
            throw new IllegalArgumentException("Отрицательный расход");
        }
        if (expense <= Math.addExact(initial.orElse(0), change)) {
            return ActionStatus.AVAILABLE;
        }
        return initial.isPresent() ? ActionStatus.IMPOSSIBLE : ActionStatus.UNKNOWN;
    }

    /**
     * Фиксирует уже проверенное расходование и поступление.
     * @param cash денежное изменение
     * @return следующий бюджет
     */
    public BranchBudget apply(CashEffect cash) {
        if (afford(cash.expense()) != ActionStatus.AVAILABLE) {
            throw new IllegalArgumentException("Недоказанная возможность оплатить действие");
        }
        return new BranchBudget(initial, Math.addExact(Math.subtractExact(change, cash.expense()), cash.receipt()));
    }
}
