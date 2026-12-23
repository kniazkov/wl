package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.production.PlannedRelease;
import java.util.List;
import java.util.Objects;

/**
 * Результат производственного этапа одного перехода между раундами.
 *
 * @param state новая позиция с учётом всех заказов, включая незавершённые
 * @param releases успешные и сорванные выпуски в порядке исполнения
 */
public record ProductionResult(WorldState state, List<PlannedRelease> releases) {
    /**
     * Фиксирует список результатов вместе с позицией.
     *
     * @throws NullPointerException если пропущена позиция, список или его элемент
     */
    public ProductionResult {
        Objects.requireNonNull(state, "state");
        releases = List.copyOf(releases);
    }
}
