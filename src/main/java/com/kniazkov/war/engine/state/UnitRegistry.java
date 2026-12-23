package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * Воины одного снимка. Страница содержит до 64 последовательных номеров.
 * При изменении копируются только индекс страниц и содержимое одной страницы.
 */
public final class UnitRegistry {
    /** Реестр до появления первого воина. */
    public static final UnitRegistry EMPTY = new UnitRegistry(PagedIndex.byUnit());

    private final PagedIndex<UnitId, Unit> units;

    private UnitRegistry(PagedIndex<UnitId, Unit> units) {
        this.units = units;
    }

    /**
     * Находит версию воина, принадлежащую этому снимку.
     *
     * @param id постоянный номер
     * @return воин или пустой результат, если в этой позиции его нет
     */
    public Optional<Unit> find(UnitId id) {
        return units.find(id);
    }

    /** {@return воины в порядке выдачи номеров, независимо от размещения по страницам} */
    public Stream<Unit> stream() {
        return units.values().sorted(Comparator.comparing(Unit::id));
    }

    UnitRegistry add(UnitId id, UnitType type, Owner owner) {
        if (find(id).isPresent()) {
            throw new IllegalArgumentException("Номер воина уже занят " + id);
        }
        return put(new Unit(id, type, owner));
    }

    UnitRegistry update(UnitId id, UnaryOperator<Unit> change) {
        Unit current = find(id).orElseThrow(() -> new IllegalArgumentException("В позиции нет воина " + id));
        Unit updated = change.apply(current);
        if (!id.equals(updated.id()) || updated.type() != current.type() || updated.owner() != current.owner()) {
            throw new IllegalArgumentException("Нельзя изменить номер, тип или владельца воина " + id);
        }
        return current == updated ? this : put(updated);
    }

    UnitRegistry without(UnitId id) {
        if (find(id).isEmpty()) {
            throw new IllegalArgumentException("В позиции нет воина " + id);
        }
        return new UnitRegistry(units.remove(Set.of(id)));
    }

    private UnitRegistry put(Unit unit) {
        return new UnitRegistry(units.put(Set.of(unit.id()), unit));
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof UnitRegistry registry && units.equals(registry.units);
    }

    @Override
    public int hashCode() {
        return units.hashCode();
    }
}
