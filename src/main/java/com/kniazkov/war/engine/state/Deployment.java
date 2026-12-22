package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.rules.stack.StackOrder;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Размещение воинов в снимке. Оба индекса изменяются вместе.
 * Стек хранит только номера, поэтому изменения очков движения не требуют его пересборки.
 */
public final class Deployment {
    /** Начальное размещение без войск. */
    public static final Deployment EMPTY = new Deployment(PagedIndex.byCell(), PagedIndex.byUnit());

    private final PagedIndex<Cell, UnitStack> stacks;
    private final PagedIndex<UnitId, Cell> locations;

    private Deployment(PagedIndex<Cell, UnitStack> stacks, PagedIndex<UnitId, Cell> locations) {
        this.stacks = stacks;
        this.locations = locations;
    }

    /**
     * Находит место воина без перебора стеков.
     *
     * @param id постоянный номер воина
     * @return клетка поля, начало замка или пустой результат для отсутствующего воина
     */
    public Optional<Cell> location(UnitId id) {
        return locations.find(id);
    }

    Optional<UnitStack> at(Cell origin) {
        return stacks.find(origin);
    }

    Cell requireLocation(UnitId id) {
        return location(id).orElseThrow(() -> new IllegalArgumentException("Воин не размещён " + id));
    }

    Cell commonLocation(Set<UnitId> members) {
        if (members.isEmpty() || members.size() > UnitStack.FIELD_LIMIT) {
            throw new IllegalArgumentException("Недопустимое число участников задания " + members.size());
        }
        Cell origin = requireLocation(members.iterator().next());
        if (!at(origin).orElseThrow().members().containsAll(members)) {
            throw new IllegalArgumentException("Воины должны находиться в одном стеке");
        }
        return origin;
    }

    Deployment place(UnitId id, StackSite site, WorldSnapshot snapshot) {
        if (location(id).isPresent()) {
            throw new IllegalArgumentException("Воин уже размещён " + id);
        }
        UnitStack stack = merge(site, List.of(id), snapshot);
        return new Deployment(stacks.put(Set.of(site.origin()), stack), locations.put(Set.of(id), site.origin()));
    }

    Deployment move(Set<UnitId> members, StackSite target, WorldSnapshot snapshot) {
        Cell from = commonLocation(members);
        if (from.equals(target.origin())) {
            throw new IllegalArgumentException("При шаге отряд должен сменить клетку");
        }
        UnitStack group = at(from).orElseThrow().select(members);
        UnitStack merged = merge(target, group.members(), snapshot);
        PagedIndex<Cell, UnitStack> next = leaving(from, members).put(Set.of(target.origin()), merged);
        return new Deployment(next, locations.put(members, target.origin()));
    }

    Deployment remove(UnitId id) {
        return location(id).map(cell -> new Deployment(leaving(cell, Set.of(id)), locations.remove(Set.of(id))))
                .orElse(this);
    }

    Deployment reorder(UnitId id, UnitRegistry units) {
        Optional<Cell> site = location(id);
        if (site.isEmpty()) {
            return this;
        }
        Cell origin = site.orElseThrow();
        UnitStack current = at(origin).orElseThrow();
        UnitStack sorted = ordered(current.members(), units);
        if (sorted.equals(current)) {
            return this;
        }
        return new Deployment(stacks.put(Set.of(origin), sorted), locations);
    }

    void validate(WorldMap map, WorldSnapshot snapshot) {
        stacks.entries().forEach(entry -> {
            Cell cell = entry.getKey();
            StackSite site = StackSite.at(map, cell);
            UnitStack stack = entry.getValue();
            if (!site.origin().equals(cell) || !ordered(stack.members(), snapshot.units()).equals(stack)) {
                throw new IllegalArgumentException("Неверное размещение или порядок стека " + cell);
            }
            checkCapacity(site, stack.members(), snapshot);
            for (UnitId id : stack.members()) {
                if (!requireLocation(id).equals(cell)) {
                    throw new IllegalArgumentException("Неверное место воина " + id);
                }
            }
        });
    }

    private UnitStack merge(StackSite site, List<UnitId> arrivals, WorldSnapshot snapshot) {
        Stream<UnitId> present = at(site.origin()).stream().flatMap(stack -> stack.members().stream());
        List<UnitId> members = Stream.concat(present, arrivals.stream()).toList();
        checkCapacity(site, members, snapshot);
        return ordered(members, snapshot.units());
    }

    private static void checkCapacity(StackSite site, List<UnitId> members, WorldSnapshot snapshot) {
        if (members.size() > site.capacity()) {
            throw new IllegalArgumentException("Отряд не помещается целиком " + site.origin());
        }
        UnitType ship = snapshot.rules().units().ship();
        if (site.castle() && members.stream().anyMatch(id -> require(snapshot.units(), id).type() == ship)) {
            throw new IllegalArgumentException("Корабль нельзя разместить в замке");
        }
    }

    private static UnitStack ordered(List<UnitId> members, UnitRegistry units) {
        List<UnitId> sorted = members.stream()
                .map(id -> require(units, id))
                .sorted(StackOrder.INSTANCE)
                .map(Unit::id)
                .toList();
        return new UnitStack(sorted);
    }

    private static Unit require(UnitRegistry units, UnitId id) {
        return units.find(id).orElseThrow(() -> new IllegalArgumentException("В позиции нет воина " + id));
    }

    private PagedIndex<Cell, UnitStack> leaving(Cell origin, Set<UnitId> members) {
        List<UnitId> remaining = at(origin).orElseThrow().members().stream()
                .filter(id -> !members.contains(id))
                .toList();
        if (remaining.isEmpty()) {
            return stacks.remove(Set.of(origin));
        }
        return stacks.put(Set.of(origin), new UnitStack(remaining));
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Deployment that
                && stacks.equals(that.stacks) && locations.equals(that.locations);
    }

    @Override
    public int hashCode() {
        return Objects.hash(stacks, locations);
    }
}
