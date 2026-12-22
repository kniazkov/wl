package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.unit.UnitId;
import java.util.Objects;
import java.util.Set;

/**
 * Неизменяемая часть сохранения с данными позиции. География хранится отдельно.
 * Снимок принадлежит ядру и не передаётся игрокам.
 *
 * @param rules правила партии, выбранные по номеру версии
 * @param nextUnitId следующий свободный номер с учётом всех выбывших воинов
 * @param takenRuins идентификаторы взятых руин
 */
public record WorldSnapshot(GameRules rules, UnitId nextUnitId, Set<Cell> takenRuins) {
    /**
     * Создаёт снимок по правилам первой версии.
     *
     * @param nextUnitId следующий свободный номер
     * @param takenRuins идентификаторы взятых руин
     */
    public WorldSnapshot(UnitId nextUnitId, Set<Cell> takenRuins) {
        this(GameRules.V1, nextUnitId, takenRuins);
    }

    /**
     * Фиксирует данные позиции независимо от дальнейших изменений исходной коллекции.
     *
     * @throws NullPointerException если отсутствуют правила, номер, множество руин или один из его элементов
     */
    public WorldSnapshot {
        Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(nextUnitId, "nextUnitId");
        takenRuins = Set.copyOf(takenRuins);
    }
}
