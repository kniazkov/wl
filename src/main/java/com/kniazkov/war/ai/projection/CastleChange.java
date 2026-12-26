package com.kniazkov.war.ai.projection;

import com.kniazkov.war.core.side.Owner;
import java.util.Objects;

/**
 * Уже вычисленное условное изменение открытой части города.
 * @param owner новый или прежний владелец
 * @param walls уровень после действия
 */
public record CastleChange(Owner owner, int walls) {
    /** Проверяет открытые границы уровня укреплений. */
    public CastleChange {
        Objects.requireNonNull(owner, "owner");
        if (walls < 0 || walls > 9) {
            throw new IllegalArgumentException("Недопустимый уровень стен");
        }
    }
}
