package com.kniazkov.war.core.economy;

/**
 * Доход и расход за один раунд по фактическому составу войск или по прогнозу выпуска.
 *
 * @param taxes налоги с замков
 * @param salaries полное жалование армии, положительная сумма или ноль
 */
public record Budget(long taxes, long salaries) {
    /**
     * Проверяет суммы до расчёта баланса.
     *
     * @throws IllegalArgumentException если доход или расход отрицателен
     */
    public Budget {
        if (taxes < 0 || salaries < 0) {
            throw new IllegalArgumentException("Доходы и расходы задаются неотрицательными суммами");
        }
    }

    /** {@return изменение казны за раунд до возможных потерь армии} */
    public long balance() {
        return taxes - salaries;
    }

    /**
     * Сравнивает дефицит с запасом без сложения казны с налогами.
     *
     * @param gold остаток в казне перед сбором налогов
     * @return истина, если золота не хватит на всю армию
     * @throws IllegalArgumentException если казна отрицательна
     */
    public boolean shortfall(long gold) {
        if (gold < 0) {
            throw new IllegalArgumentException("Отрицательный остаток казны");
        }
        return salaries - taxes > gold;
    }
}
