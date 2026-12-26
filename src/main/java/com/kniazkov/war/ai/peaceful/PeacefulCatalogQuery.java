package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.defense.ThreatResult;
import com.kniazkov.war.ai.projection.PresumedPosition;
import java.util.List;
import java.util.Objects;

/**
 * Структурный перебор небоевых мест и составов, без маршрутов и боёв.
 * @param position неизменяемая ветвь
 * @param threats полученные на той же ветви факты P07
 * @param ordinaryPerOrigin максимальное число обычных целей одного стека
 */
public record PeacefulCatalogQuery(PresumedPosition position, List<ThreatResult> threats, int ordinaryPerOrigin) {
    /** Независимая от обязательных целей квота. */
    public PeacefulCatalogQuery {
        Objects.requireNonNull(position);
        threats = List.copyOf(threats);
        if (ordinaryPerOrigin < 0) {
            throw new IllegalArgumentException("Отрицательная квота целей");
        }
    }
}
