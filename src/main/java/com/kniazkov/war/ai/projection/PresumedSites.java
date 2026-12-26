package com.kniazkov.war.ai.projection;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import java.util.HashSet;
import java.util.Set;

/**
 * Общеизвестные значки особых объектов без содержимого мешков или справочника.
 * @param bags места видимых мешков
 * @param guarded охраняемые руины
 * @param readers стороны, получившие доступ в условной ветви, не исходная история
 */
public record PresumedSites(Set<Cell> bags, Set<Cell> guarded, Set<Side> readers) {
    /** Фиксирует только общедоступные отметки. */
    public PresumedSites {
        bags = Set.copyOf(bags);
        guarded = Set.copyOf(guarded);
        readers = Set.copyOf(readers);
    }

    /**
     * Начальная позиция без сведений о посещённых библиотеках.
     * @param bags видимые мешки
     * @param guarded охраняемые руины
     */
    public PresumedSites(Set<Cell> bags, Set<Cell> guarded) {
        this(bags, guarded, Set.of());
    }

    PresumedSites withReaders(Set<Side> added) {
        var next = new HashSet<>(readers);
        next.addAll(added);
        return new PresumedSites(bags, guarded, next);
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
        return new PresumedSites(nextBags, nextRuins, readers);
    }
}
