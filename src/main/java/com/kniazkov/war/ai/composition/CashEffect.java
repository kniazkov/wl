package com.kniazkov.war.ai.composition;

/**
 * Известные денежные последствия одного действия: перед поступлением надо оплатить расход.
 * @param expense расход
 * @param receipt поступление
 */
public record CashEffect(long expense, long receipt) {
    /** Действие без известного денежного изменения. */
    public static final CashEffect NONE = new CashEffect(0, 0);

    /** Не допускает отрицательных расходов и поступлений. */
    public CashEffect {
        if (expense < 0 || receipt < 0) {
            throw new IllegalArgumentException("Отрицательная денежная операция");
        }
    }
}
