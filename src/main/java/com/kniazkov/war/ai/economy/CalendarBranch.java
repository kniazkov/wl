package com.kniazkov.war.ai.economy;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Ветвь действий и, при необходимости, конкретных выборов дезертиров.
 * @param name имя варианта
 * @param events заданные события
 * @param desertions по раундам — последовательности выбранных дезертиров, не погибших при падении
 */
public record CalendarBranch(String name, List<CalendarEvent> events, Map<Integer, List<FighterId>> desertions) {
    /** Фиксирует вложенные коллекции. */
    public CalendarBranch {
        Objects.requireNonNull(name, "name");
        events = List.copyOf(events);
        desertions = desertions.entrySet().stream().collect(Collectors.toUnmodifiableMap(
                Map.Entry::getKey, entry -> List.copyOf(entry.getValue())));
    }
}
