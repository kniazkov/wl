package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import java.util.Objects;
import java.util.Set;

/**
 * Неизменяемая часть сохранения с данными позиции. География хранится отдельно.
 * Снимок принадлежит ядру и не передаётся игрокам.
 *
 * @param nextUnitId следующий свободный номер с учётом всех выбывших воинов
 * @param takenRuins идентификаторы взятых руин
 */
public record WorldSnapshot(UnitId nextUnitId, Set<Cell> takenRuins) {
    /**
     * Фиксирует данные позиции независимо от дальнейших изменений исходной коллекции.
     *
     * @throws NullPointerException если нет номера, множества руин или одного из его элементов
     */
    public WorldSnapshot {
        Objects.requireNonNull(nextUnitId, "nextUnitId");
        takenRuins = Set.copyOf(takenRuins);
    }
}
