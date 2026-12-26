package com.kniazkov.war.ai.projection;

import com.kniazkov.war.core.map.Cell;
import java.util.HashSet;
import java.util.Set;

/**
 * Общеизвестные значки особых объектов без содержимого мешков или справочника.
 * @param bags места видимых мешков
 * @param guarded охраняемые руины
 */
public record PresumedSites(Set<Cell> bags, Set<Cell> guarded) {
    /** Фиксирует только общедоступные отметки. */
    public PresumedSites {
        bags = Set.copyOf(bags);
        guarded = Set.copyOf(guarded);
    }

    PresumedSites after(ProjectionDelta delta) {
        if (!bags.containsAll(delta.clearedBags())) {
            throw new IllegalArgumentException("Нельзя убрать отсутствующий значок мешка");
        }
        var nextBags = new HashSet<>(bags);
        nextBags.removeAll(delta.clearedBags());
        nextBags.addAll(delta.addedBags());
        var nextRuins = new HashSet<>(guarded);
        if (!nextRuins.containsAll(delta.takenRuins())) {
            throw new IllegalArgumentException("Руины уже взяты или их нет в модели");
        }
        nextRuins.removeAll(delta.takenRuins());
        return new PresumedSites(nextBags, nextRuins);
    }
}
