package com.kniazkov.war.ai.projection;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import java.util.Objects;

/**
 * Воин предположенной позиции, с явным разделением открытых ссылок и модели правил.
 * @param reference ссылка исходного наблюдателя, не новая постоянная личность
 * @param cell исходное или условно рассчитанное место
 * @param model локальный воин для общих правил: начально базовая сила, обычный полный запас, без бонусов
 * @param knowledge установленные факты, не подставленные модельные значения
 */
public record PresumedFighter(FighterRef reference, Cell cell, Unit model, FighterKnowledge knowledge) {
    /** Фиксирует ссылку, локальную модель и фактическую степень знания. */
    public PresumedFighter {
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(cell, "cell");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(knowledge, "knowledge");
    }

    PresumedFighter placed(Cell next, Unit unit) {
        if (!model.id().equals(unit.id()) || model.owner() != unit.owner() || model.type() != unit.type()
                || unit.remainingMovement() > model.remainingMovement()) {
            throw new IllegalArgumentException("Недопустимый переход локального бойца в одном ходу");
        }
        // Результат условной ветви не превращается в наблюдение за настоящей партией.
        return new PresumedFighter(reference, next, unit, FighterKnowledge.UNKNOWN);
    }
}
