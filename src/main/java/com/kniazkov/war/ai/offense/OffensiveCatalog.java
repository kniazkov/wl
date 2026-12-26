package com.kniazkov.war.ai.offense;

import java.util.List;

/**
 * Неизменяемый вход для дальнейшего поиска реальных ударов.
 * @param targets открытые враждебные цели
 * @param stacks варианты составов по исходным стекам
 */
public record OffensiveCatalog(List<OffensiveTarget> targets, List<OffensiveGroups> stacks) {
    /** Фиксирует порядок перебора. */
    public OffensiveCatalog {
        targets = List.copyOf(targets);
        stacks = List.copyOf(stacks);
    }

    /** {@return число не перечисленных составов по всем стекам} */
    public long omittedGroups() {
        return stacks.stream().mapToLong(OffensiveGroups::omitted).sum();
    }
}
