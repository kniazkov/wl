package com.kniazkov.war.ai.defense;

import com.kniazkov.war.core.map.Cell;
import java.util.Objects;

/**
 * Ожидаемый момент штурма, переданный P07 или планировщиком.
 * @param castle верхняя левая клетка замка
 * @param attack срок атаки и цвет нападающего
 */
public record AttackDeadline(Cell castle, TurnMoment attack) {
    /** Проверяет наличие цели и срока. */
    public AttackDeadline {
        Objects.requireNonNull(castle, "castle");
        Objects.requireNonNull(attack, "attack");
    }
}
