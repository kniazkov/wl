package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Известные сведения о цели боя.
 * @param cell клетка поля либо верхняя левая клетка города
 * @param owner текущий владелец
 * @param walls укрепления, отсутствуют в поле
 * @param lastCastle является ли этот город последним у защищающейся стороны
 */
public record BattleTarget(Cell cell, Owner owner, OptionalInt walls, boolean lastCastle) {
    /** Проверяет вид цели, уровень стен и условие выбытия. */
    public BattleTarget {
        Objects.requireNonNull(cell, "cell");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(walls, "walls");
        if (walls.isPresent() && (walls.getAsInt() < 0 || walls.getAsInt() > 9)
                || lastCastle && (walls.isEmpty() || !(owner instanceof Side))) {
            throw new IllegalArgumentException("Недопустимые сведения о цели боя");
        }
    }
}
