package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.unit.UnitId;
import java.util.Objects;

/**
 * Результат выдачи номера. Ядро продолжает размещение воинов с полученной позиции.
 *
 * @param id номер размещаемого воина
 * @param state позиция, в которой счётчик уже указывает на следующий свободный номер
 */
public record UnitIdAllocation(UnitId id, WorldState state) {
    /**
     * Проверяет наличие обеих частей результата.
     *
     * @throws NullPointerException если не указан номер или новая позиция
     */
    public UnitIdAllocation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(state, "state");
    }
}
