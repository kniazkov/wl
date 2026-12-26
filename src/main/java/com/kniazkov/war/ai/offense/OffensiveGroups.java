package com.kniazkov.war.ai.offense;

import com.kniazkov.war.core.map.Cell;
import java.util.List;

/**
 * Конечная выборка составов одного стека.
 * @param origin каноническая исходная клетка
 * @param groups структурные варианты в порядке перебора
 * @param total точное число всех непустых подмножеств допустимого размера
 */
public record OffensiveGroups(Cell origin, List<OffensiveGroup> groups, long total) {
    /** Фиксирует результаты без подмены отсечения невозможностью действия. */
    public OffensiveGroups {
        groups = List.copyOf(groups);
        if (groups.size() > total || groups.stream().anyMatch(group -> !group.origin().equals(origin))
                || groups.stream().distinct().count() != groups.size()) {
            throw new IllegalArgumentException("Несогласованный список составов");
        }
    }

    /** {@return число структурных составов, вообще не перечисленных из-за лимита} */
    public long omitted() {
        return total - groups.size();
    }
}
