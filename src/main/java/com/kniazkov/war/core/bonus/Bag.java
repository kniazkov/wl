package com.kniazkov.war.core.bonus;

import java.util.List;

/**
 * Все вещи в одном месте. Положение мешка задаёт ключ в снимке партии.
 *
 * @param bonuses бонусы в порядке поступления, по одной записи на каждый экземпляр
 */
public record Bag(List<Bonus> bonuses) {
    /**
     * Сохраняет независимый неизменяемый список, включая повторы.
     *
     * @throws IllegalArgumentException если в мешке нет вещей
     * @throws NullPointerException если отсутствует список или один из бонусов
     */
    public Bag {
        bonuses = List.copyOf(bonuses);
        if (bonuses.isEmpty()) {
            throw new IllegalArgumentException("Пустой мешок не занимает клетку");
        }
    }
}
