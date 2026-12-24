package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.rules.stack.StackOrder;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * Воины одного снимка. Страница содержит до 64 последовательных номеров.
 * Индекс стороны включает также зарегистрированных, но ещё не размещённых воинов.
 * При изменении характеристик воина индекс номеров остаётся прежним.
 */
public final class UnitRegistry {
    /** Реестр до появления первого воина. */
    public static final UnitRegistry EMPTY = new UnitRegistry(PagedIndex.byUnit(),
            new SideIndex<>(PagedIndex.byUnit()));

    private final PagedIndex<UnitId, Unit> units;
    private final SideIndex<UnitId, UnitId> bySide;

    private UnitRegistry(PagedIndex<UnitId, Unit> units, SideIndex<UnitId, UnitId> bySide) {
        this.units = units;
        this.bySide = bySide;
    }

    /**
     * Восстанавливает реестр без выдачи новых номеров или повторного применения бонусов.
     * @param saved воины с исходными номерами, включая ещё не размещённых
     * @return реестр этой позиции
     * @throws IllegalArgumentException если номер указан дважды
     */
    public static UnitRegistry restore(List<Unit> saved) {
        var entries = new HashMap<UnitId, Unit>();
        var owners = new EnumMap<Side, Map<UnitId, UnitId>>(Side.class);
        for (Unit unit : saved) {
            UnitId id = unit.id();
            if (entries.put(id, unit) != null) {
                throw new IllegalArgumentException("Повторный номер воина " + id);
            }
            if (unit.owner() instanceof Side side) {
                owners.computeIfAbsent(side, ignored -> new HashMap<>()).put(id, id);
            }
        }
        return new UnitRegistry(EMPTY.units.rebuild(entries), EMPTY.bySide.rebuild(owners));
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

    Unit require(UnitId id) {
        return find(id).orElseThrow(() -> new IllegalArgumentException("В позиции нет воина " + id));
    }

    UnitStack orderedStack(List<UnitId> members) {
        List<Unit> sorted = members.stream().map(this::require).sorted(StackOrder.INSTANCE).toList();
        Owner owner = sorted.getFirst().owner();
        if (sorted.stream().anyMatch(unit -> unit.owner() != owner)) {
            throw new IllegalArgumentException("Нельзя объединять воинов разных владельцев");
        }
        return new UnitStack(owner, sorted.stream().map(Unit::id).toList());
    }

    /** {@return воины в порядке выдачи номеров, независимо от размещения по страницам} */
    public Stream<Unit> stream() {
        return units.values().sorted(Comparator.comparing(Unit::id));
    }

    /** {@return стороны с хотя бы одним зарегистрированным воином, без нейтральных защитников} */
    public Set<Side> owners() {
        return bySide.groups().keySet();
    }

    Set<UnitId> ids(Side side) {
        return Set.copyOf(bySide.values(side).toList());
    }

    UnitRegistry add(UnitId id, UnitType type, Owner owner) {
        if (find(id).isPresent()) {
            throw new IllegalArgumentException("Номер воина уже занят " + id);
        }
        var index = owner instanceof Side side ? bySide.put(side, id, id) : bySide;
        return new UnitRegistry(units.put(Set.of(id), new Unit(id, type, owner)), index);
    }

    UnitRegistry update(UnitId id, UnaryOperator<Unit> change) {
        Unit current = require(id);
        Unit updated = change.apply(current);
        if (!id.equals(updated.id()) || updated.type() != current.type() || updated.owner() != current.owner()) {
            throw new IllegalArgumentException("Нельзя изменить номер, тип или владельца воина " + id);
        }
        return current == updated ? this : new UnitRegistry(units.put(Set.of(id), updated), bySide);
    }

    UnitRegistry without(UnitId id) {
        Unit lost = require(id);
        var index = lost.owner() instanceof Side side ? bySide.remove(side, id) : bySide;
        return new UnitRegistry(units.remove(Set.of(id)), index);
    }

    UnitRegistry without(Side side, Set<UnitId> ids) {
        return new UnitRegistry(units.remove(ids), bySide.without(side));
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
