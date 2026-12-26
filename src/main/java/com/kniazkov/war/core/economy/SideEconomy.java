package com.kniazkov.war.core.economy;

/**
 * Собственные средства стороны и право давать новые заказы всем её замкам.
 *
 * @param gold золото в казне после последнего завершённого действия
 * @param productionBlocked действует ли общая блокировка заказов после дезертирства
 */
public record SideEconomy(long gold, boolean productionBlocked) {
    /** Казна перед первым сбором налогов. */
    public static final SideEconomy INITIAL = new SideEconomy(250, false);

    /**
     * Проверяет согласованность остатка и блокировки.
     *
     * @throws IllegalArgumentException если казна отрицательна или заказы закрыты при наличии денег
     */
    public SideEconomy {
        if (gold < 0 || productionBlocked && gold > 0) {
            throw new IllegalArgumentException("Недопустимый остаток казны для состояния заказов");
        }
    }

    /**
     * Зачисляет полученное золото. Первая монета снимает блокировку.
     *
     * @param amount сумма поступления
     * @return состояние после зачисления
     * @throws IllegalArgumentException если сумма отрицательна
     * @throws ArithmeticException если остаток не помещается в long
     */
    public SideEconomy credited(long amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Отрицательное поступление золота");
        }
        return amount == 0 ? this : new SideEconomy(Math.addExact(gold, amount), false);
    }

    /**
     * Оплачивает покупку. Расход последней монеты сохраняет право заказывать войска.
     *
     * @param amount стоимость в золотых
     * @return состояние после списания
     * @throws IllegalArgumentException если стоимость отрицательна
     * @throws IllegalStateException если денег не хватает
     */
    public SideEconomy spent(long amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Отрицательная стоимость");
        }
        if (amount > gold) {
            throw new IllegalStateException("Недостаточно золота в казне");
        }
        return amount == 0 ? this : new SideEconomy(gold - amount, false);
    }

    /**
     * После завершённого действия снимает прежнюю блокировку при первом профиците.
     * @param budget доходы и фактическое жалование
     * @return состояние права на новые заказы
     */
    public SideEconomy review(Budget budget) {
        return productionBlocked && budget.balance() > 0 ? new SideEconomy(0, false) : this;
    }

    /**
     * Завершает выплату без дезертирства. Промежуточный налог сам по себе не снимает блокировку.
     * @param budget доходы и жалование всей фактически размещённой армии
     * @return остаток и прежнее либо снятое ограничение
     */
    public SideEconomy paid(Budget budget) {
        if (budget.shortfall(gold)) {
            throw new IllegalStateException("На выплату не хватает золота");
        }
        long balance = budget.balance();
        return balance >= 0 ? credited(balance) : spent(-balance);
    }

    /**
     * Завершает дефицитную выплату после всех потерь: остаток всегда ноль.
     * @param remaining доходы и расходы уцелевшей армии
     * @return новая блокировка либо её немедленное снятие при профиците
     */
    public static SideEconomy afterDesertion(Budget remaining) {
        return new SideEconomy(0, true).review(remaining);
    }
}
