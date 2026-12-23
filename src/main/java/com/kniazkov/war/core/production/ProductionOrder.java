package com.kniazkov.war.core.production;

import com.kniazkov.war.core.unit.UnitType;
import java.util.Objects;

/**
 * Подготовка одного воина или корабля. Бонус сокращает срок, но не увеличивает затраченное время.
 *
 * @param type тип войск
 * @param spentRounds число фактически затраченных раундов
 * @param remainingRounds остаток до выпуска, ноль у готового заказа до размещения
 */
public record ProductionOrder(UnitType type, int spentRounds, int remainingRounds) {
    /**
     * Начинает подготовку с полным сроком до первого перехода между раундами.
     *
     * @param type тип выпускаемого воина или корабля
     * @throws IllegalArgumentException если этот тип нельзя производить
     */
    public ProductionOrder(UnitType type) {
        this(type, 0, duration(type));
    }

    /**
     * Проверяет согласованность прогресса с базовым сроком заказа.
     *
     * @throws IllegalArgumentException если этот тип нельзя производить или указано невозможное время
     */
    public ProductionOrder {
        int total = duration(type);
        if (spentRounds < 0 || spentRounds > total || remainingRounds < 0 || remainingRounds > total - spentRounds) {
            throw new IllegalArgumentException("Неверный прогресс производства");
        }
        if (spentRounds == 0 && remainingRounds != total) {
            throw new IllegalArgumentException("Срок нового заказа ещё не сокращён бонусами");
        }
    }

    /** {@return готов ли воин к размещению} */
    public boolean ready() {
        return remainingRounds == 0;
    }

    /**
     * Засчитывает один переход между раундами. Учитывает бонусы только при первом переходе.
     *
     * @param bonuses число бонусов производства у рыцарей гарнизона
     * @return состояние заказа после одного раунда подготовки
     * @throws IllegalArgumentException если количество бонусов отрицательно
     * @throws IllegalStateException если заказ уже готов
     */
    public ProductionOrder advance(int bonuses) {
        if (bonuses < 0) {
            throw new IllegalArgumentException("Отрицательное количество бонусов");
        }
        if (ready()) {
            throw new IllegalStateException("Нужно завершить размещение готового воина");
        }
        int reduction = spentRounds == 0 ? bonuses : 0;
        return new ProductionOrder(type, spentRounds + 1, Math.max(0, remainingRounds - 1 - reduction));
    }

    private static int duration(UnitType type) {
        return Objects.requireNonNull(type, "type").productionTime()
                .orElseThrow(() -> new IllegalArgumentException("Замки не производят " + type.code()));
    }
}
