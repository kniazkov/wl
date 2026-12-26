package com.kniazkov.war.ai.economy;

/**
 * Отдельные денежные потоки завершённой фазы.
 * @param guaranteed поступления от уже известных владений или заданного гарантированного события
 * @param contingent поступления в этой ветви от захвата или условной награды
 * @param expenses разовые расходы
 * @param salaries фактически оплаченные воины
 */
public record CashFlow(long guaranteed, long contingent, long expenses, long salaries) {
    /** Фаза без движения золота. */
    public static final CashFlow NONE = new CashFlow(0, 0, 0, 0);
}
