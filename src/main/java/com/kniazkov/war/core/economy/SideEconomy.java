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
}
