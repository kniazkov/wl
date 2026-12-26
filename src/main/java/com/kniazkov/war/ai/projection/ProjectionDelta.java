package com.kniazkov.war.ai.projection;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.combat.PlacedFighter;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Результат уже проверенного условного действия, не игровой приказ и не новое наблюдение.
 * @param placements локальные воины после изменения места или характеристик в порядке прибытия;
 *                   для перестройки боевого строя передаётся весь затронутый состав
 * @param removed локальные номера погибших или выбывших
 * @param castles изменившиеся публичные владельцы и стены
 * @param addedBags новые значки мешков в условной ветви
 * @param clearedBags исчезнувшие значки мешков
 * @param takenRuins руины, взятые в этой ветви
 * @param recruited проверенные места новых локальных бойцов в порядке размещения
 */
public record ProjectionDelta(List<PlacedFighter> placements, Set<UnitId> removed, Map<Cell, CastleChange> castles,
                              Set<Cell> addedBags, Set<Cell> clearedBags, Set<Cell> takenRuins,
                              List<RecruitPlacement> recruited) {
    /** Фиксирует атомарное изменение состава, не выполняя его. */
    public ProjectionDelta {
        placements = List.copyOf(placements);
        removed = Set.copyOf(removed);
        castles = Map.copyOf(castles);
        addedBags = Set.copyOf(addedBags);
        clearedBags = Set.copyOf(clearedBags);
        takenRuins = Set.copyOf(takenRuins);
        recruited = List.copyOf(recruited);
        if (!Collections.disjoint(addedBags, clearedBags)) {
            throw new IllegalArgumentException("Противоречивые отметки мешков");
        }
    }

    /**
     * Переход существующего состава без пополнений.
     * @param placements изменения положения и характеристик
     * @param removed выбывшие
     * @param castles изменения городов
     * @param addedBags появившиеся мешки
     * @param clearedBags исчезнувшие мешки
     * @param takenRuins взятые руины
     */
    public ProjectionDelta(List<PlacedFighter> placements, Set<UnitId> removed, Map<Cell, CastleChange> castles,
                           Set<Cell> addedBags, Set<Cell> clearedBags, Set<Cell> takenRuins) {
        this(placements, removed, castles, addedBags, clearedBags, takenRuins, List.of());
    }

    /**
     * Создаёт изменение только мест и остатков движения.
     * @param placements результаты проверенного перемещения
     * @return условное изменение
     */
    public static ProjectionDelta movement(List<PlacedFighter> placements) {
        return new ProjectionDelta(placements, Set.of(), Map.of(), Set.of(), Set.of(), Set.of());
    }
}
