package com.kniazkov.war.ai.projection;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Доступные обеим сторонам модели личные характеристики, отдельно от допущений расчёта.
 * @param strength установленная личная сила
 * @param movement установленный фактический остаток движения
 * @param bonuses известный состав бонусов (пустой список отличается от неизвестного)
 * @param temples известные посещённые храмы
 */
public record FighterKnowledge(OptionalInt strength, OptionalInt movement, Optional<List<Bonus>> bonuses,
                               Optional<Set<Cell>> temples) {
    /** По одному видимому значку никакая из личных характеристик не установлена. */
    public static final FighterKnowledge UNKNOWN = new FighterKnowledge(
            OptionalInt.empty(), OptionalInt.empty(), Optional.empty(), Optional.empty());

    /** Фиксирует известные коллекции; отсутствие сведений не означает пустой инвентарь. */
    public FighterKnowledge {
        Objects.requireNonNull(strength, "strength");
        Objects.requireNonNull(movement, "movement");
        bonuses = bonuses.map(List::copyOf);
        temples = temples.map(Set::copyOf);
    }
}
