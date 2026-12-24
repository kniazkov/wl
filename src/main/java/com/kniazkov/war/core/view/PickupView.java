package com.kniazkov.war.core.view;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import java.util.List;
import java.util.Objects;

/**
 * Открытое предложение подбора для владельца рыцарей.
 * @param cell клетка поля или верхняя левая клетка замка
 * @param knights все свои рыцари в порядке строя
 * @param bonuses экземпляры вещей в мешке в порядке поступления
 */
public record PickupView(Cell cell, List<Unit> knights, List<Bonus> bonuses) implements PendingDecision {
    /**
     * Фиксирует текущие списки. Окно нескольких рыцарей можно оставить открытым после последнего переноса.
     * @throws IllegalArgumentException если некому выбирать или единственному рыцарю нечего предложить
     */
    public PickupView {
        Objects.requireNonNull(cell, "cell");
        knights = List.copyOf(knights);
        bonuses = List.copyOf(bonuses);
        if (knights.isEmpty() || knights.size() == 1 && bonuses.isEmpty()) {
            throw new IllegalArgumentException("Нет доступного подбора на клетке " + cell);
        }
    }
}
