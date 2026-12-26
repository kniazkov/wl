package com.kniazkov.war.ai.projection;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import java.util.Objects;

/**
 * Уже проверенное правилами место нового бойца отвечающего цвета. Локальный номер
 * выдаёт только состав условной ветви; настоящий номер партии сюда не передаётся.
 * @param reference происхождение нового бойца
 * @param cell каноническая клетка размещения
 */
public record RecruitPlacement(FighterRef.Recruited reference, Cell cell) {
    /** Фиксирует проверяемое размещение. */
    public RecruitPlacement {
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(cell, "cell");
    }
}
