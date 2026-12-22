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
 * @param units версии воинов, присутствующих в позиции
 */
public record WorldSnapshot(GameRules rules, UnitId nextUnitId, Set<Cell> takenRuins, UnitRegistry units) {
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
     * Создаёт снимок без воинов, сохраняя следующий свободный номер.
     *
     * @param rules правила партии
     * @param nextUnitId следующий свободный номер
     * @param takenRuins идентификаторы взятых руин
     */
    public WorldSnapshot(GameRules rules, UnitId nextUnitId, Set<Cell> takenRuins) {
        this(rules, nextUnitId, takenRuins, UnitRegistry.EMPTY);
    }

    /**
     * Фиксирует данные позиции независимо от дальнейших изменений исходной коллекции.
     *
     * @throws NullPointerException если отсутствует обязательное значение или элемент множества руин
     */
    public WorldSnapshot {
        Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(nextUnitId, "nextUnitId");
        takenRuins = Set.copyOf(takenRuins);
        Objects.requireNonNull(units, "units");
    }
}
