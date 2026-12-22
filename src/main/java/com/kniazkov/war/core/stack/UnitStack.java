package com.kniazkov.war.core.stack;

import com.kniazkov.war.core.unit.UnitId;
import java.util.List;
import java.util.Set;

/**
 * Все защитники одной клетки или одного замка в порядке строя. Задания хранятся отдельно.
 *
 * @param members номера воинов от первого до последнего
 */
public record UnitStack(List<UnitId> members) {
    /** Вместимость клетки вне замка и наибольший размер движущегося отряда. */
    public static final int FIELD_LIMIT = 8;

    /** Вместимость общего гарнизона четырёх клеток замка. */
    public static final int CASTLE_LIMIT = 32;

    /**
     * Фиксирует непустой состав без повторяющихся номеров.
     *
     * @throws IllegalArgumentException если состав пуст, превышает предел гарнизона или содержит повторы
     */
    public UnitStack {
        members = List.copyOf(members);
        if (members.isEmpty() || members.size() > CASTLE_LIMIT || Set.copyOf(members).size() != members.size()) {
            throw new IllegalArgumentException("Недопустимый состав стека " + members);
        }
    }

    /**
     * Выбирает участников действия в порядке текущего строя независимо от порядка выделения.
     *
     * @param selected номера выделенных воинов
     * @return состав отряда для одного действия
     * @throws IllegalArgumentException если выбраны воины из разных мест, никто или больше восьми
     */
    public UnitStack select(Set<UnitId> selected) {
        if (selected.isEmpty() || selected.size() > FIELD_LIMIT || !members.containsAll(selected)) {
            throw new IllegalArgumentException("Недопустимый выбор воинов " + selected);
        }
        return new UnitStack(members.stream().filter(selected::contains).toList());
    }
}
