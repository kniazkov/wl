package com.kniazkov.war.core.ruins;

/**
 * Золото для казны победителя.
 *
 * @param amount точная сумма в золотых
 */
public record GoldReward(int amount) implements RuinsReward {
    /**
     * Проверяет общие границы суммы. Диапазон конкретного защитника проверяется при создании руин.
     *
     * @throws IllegalArgumentException если сумма вне диапазона от 1000 до 3000 включительно
     */
    public GoldReward {
        if (amount < 1000 || amount > 3000) {
            throw new IllegalArgumentException("Недопустимая сумма в руинах " + amount);
        }
    }
}
