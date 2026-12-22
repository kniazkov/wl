package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * Воины одного снимка. Страница содержит до 64 последовательных номеров.
 * При изменении копируются только индекс страниц и содержимое одной страницы.
 */
public final class UnitRegistry {
    /** Реестр до появления первого воина. */
    public static final UnitRegistry EMPTY = new UnitRegistry(Map.of());

    private static final int PAGE_SIZE = 64;

    private final Map<Long, Map<UnitId, Unit>> pages;

    private UnitRegistry(Map<Long, Map<UnitId, Unit>> pages) {
        this.pages = Map.copyOf(pages);
    }

    /**
     * Находит версию воина, принадлежащую этому снимку.
     *
     * @param id постоянный номер
     * @return воин или пустой результат, если в этой позиции его нет
     */
    public Optional<Unit> find(UnitId id) {
        return Optional.ofNullable(page(id).get(id));
    }

    /** {@return воины в порядке выдачи номеров, независимо от размещения по страницам} */
    public Stream<Unit> stream() {
        return pages.values().stream()
                .flatMap(page -> page.values().stream())
                .sorted(Comparator.comparing(Unit::id));
    }

    UnitRegistry add(UnitId id, UnitType type) {
        if (page(id).containsKey(id)) {
            throw new IllegalArgumentException("Номер воина уже занят " + id);
        }
        return put(new Unit(id, type));
    }

    UnitRegistry update(UnitId id, UnaryOperator<Unit> change) {
        Unit current = find(id).orElseThrow(() -> new IllegalArgumentException("В позиции нет воина " + id));
        Unit updated = change.apply(current);
        if (!id.equals(updated.id()) || updated.type() != current.type()) {
            throw new IllegalArgumentException("Нельзя изменить номер или тип воина " + id);
        }
        return current == updated ? this : put(updated);
    }

    UnitRegistry without(UnitId id) {
        Map<UnitId, Unit> updated = new HashMap<>(page(id));
        if (updated.remove(id) == null) {
            throw new IllegalArgumentException("В позиции нет воина " + id);
        }
        return withPage(id, updated);
    }

    private Map<UnitId, Unit> page(UnitId id) {
        return pages.getOrDefault(pageNumber(id), Map.of());
    }

    private UnitRegistry put(Unit unit) {
        UnitId id = unit.id();
        Map<UnitId, Unit> updated = new HashMap<>(page(id));
        updated.put(id, unit);
        return withPage(id, updated);
    }

    private UnitRegistry withPage(UnitId id, Map<UnitId, Unit> page) {
        long number = pageNumber(id);
        Map<Long, Map<UnitId, Unit>> updated = new HashMap<>(pages);
        if (page.isEmpty()) {
            updated.remove(number);
        } else {
            updated.put(number, Map.copyOf(page));
        }
        return updated.isEmpty() ? EMPTY : new UnitRegistry(updated);
    }

    private static long pageNumber(UnitId id) {
        return (id.value() - 1) / PAGE_SIZE;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof UnitRegistry registry && pages.equals(registry.pages);
    }

    @Override
    public int hashCode() {
        return pages.hashCode();
    }
}
