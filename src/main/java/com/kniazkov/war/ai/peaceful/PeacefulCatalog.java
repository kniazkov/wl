package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.core.map.Cell;
import java.util.List;
import java.util.Set;

/**
 * Каталог небоевых переходов до проверки P03/P07.
 * @param stacks исходные стеки и ограниченный перебор
 * @param mandatoryTargets последние свои замки, даже если ни один резерв ещё не найден
 */
public record PeacefulCatalog(List<PeacefulStack> stacks, Set<Cell> mandatoryTargets) {
    /** Сохраняет цели независимо от лимита обычных действий. */
    public PeacefulCatalog {
        stacks = List.copyOf(stacks);
        mandatoryTargets = Set.copyOf(mandatoryTargets);
    }
}
