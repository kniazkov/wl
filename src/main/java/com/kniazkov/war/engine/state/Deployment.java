package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.rules.stack.StackOrder;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Размещение и принадлежность войск в снимке. Индексы обновляются вместе со стеком.
 * Стек хранит общего владельца и номера воинов. Изменение очков движения сохраняет прежний стек.
 */
public final class Deployment {
    /** Начальное размещение без войск. */
    public static final Deployment EMPTY = new Deployment(PagedIndex.byCell(), PagedIndex.byUnit(), Ownership.EMPTY);

    private final PagedIndex<Cell, UnitStack> stacks;
    private final PagedIndex<UnitId, Cell> locations;
    private final Ownership ownership;

    private Deployment(PagedIndex<Cell, UnitStack> stacks, PagedIndex<UnitId, Cell> locations, Ownership ownership) {
        this.stacks = stacks;
        this.locations = locations;
        this.ownership = ownership;
    }

    static Deployment initial(Map<Cell, CastleState> castles) {
        return new Deployment(EMPTY.stacks, EMPTY.locations, Ownership.initial(castles));
    }

    /**
     * Перечисляет принадлежащие стороне замки, включая пустые.
     * @param side сторона партии
     * @return верхние левые клетки замков в порядке строк и столбцов
     */
    public List<Cell> castlesOf(Side side) {
        return ownership.castlesOf(side);
    }

    /**
     * Перечисляет замки в порядке начала непрерывного владения.
     * @param side сторона партии
     * @return неизменяемый список верхних левых клеток в порядке захвата
     */
    public List<Cell> castlesInCaptureOrder(Side side) {
        return ownership.captureOrder().of(side);
    }

    /** {@return неизменяемое множество владельцев хотя бы одного замка без заданного порядка} */
    public Set<Side> castleOwners() {
        return ownership.castleOwners();
    }

    /**
     * Перечисляет места всех стеков стороны, включая гарнизоны.
     * @param side сторона партии
     * @return клетки поля и начала замков в порядке строк и столбцов
     */
    public List<Cell> stacksOf(Side side) {
        return ownership.stacksOf(side);
    }

    Optional<Owner> ownerAt(StackSite site) {
        return site.castle() ? Optional.of(castle(site.origin()).owner())
                : at(site.origin()).map(UnitStack::owner);
    }

    CastleState castle(Cell origin) {
        return ownership.castle(origin);
    }

    Deployment withCastle(Cell origin, CastleState updated) {
        CastleState current = castle(origin);
        if (current == updated) {
            return this;
        }
        if (current.spec() != updated.spec()) {
            throw new IllegalArgumentException("Нельзя заменить постоянные данные замка " + origin);
        }
        if (current.owner() != updated.owner() && at(origin).isPresent()) {
            throw new IllegalStateException("В замке остался гарнизон прежнего владельца " + origin);
        }
        return new Deployment(stacks, locations, ownership.withCastle(origin, updated));
    }

    /**
     * Находит место воина без перебора стеков.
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

    Cell commonLocation(Side side, Set<UnitId> members) {
        if (members.isEmpty() || members.size() > UnitStack.FIELD_LIMIT) {
            throw new IllegalArgumentException("Недопустимое число участников задания " + members.size());
        }
        Cell origin = requireLocation(members.iterator().next());
        UnitStack stack = at(origin).orElseThrow();
        if (stack.owner() != side || !stack.members().containsAll(members)) {
            throw new IllegalArgumentException("Для приказа нужны воины одного своего стека");
        }
        return origin;
    }

    Deployment place(UnitId id, StackSite site, WorldSnapshot snapshot) {
        if (location(id).isPresent()) {
            throw new IllegalArgumentException("Воин уже размещён " + id);
        }
        UnitStack stack = merge(site, List.of(id), snapshot);
        Cell origin = site.origin();
        Ownership updated = at(origin).isEmpty() ? ownership.withStack(origin, stack.owner()) : ownership;
        return new Deployment(stacks.put(Set.of(origin), stack), locations.put(Set.of(id), origin), updated);
    }

    Deployment move(Side side, Set<UnitId> members, StackSite target, WorldSnapshot snapshot) {
        Cell from = commonLocation(side, members);
        if (from.equals(target.origin())) {
            throw new IllegalArgumentException("При шаге отряд должен сменить клетку");
        }
        UnitStack group = at(from).orElseThrow().select(members);
        UnitStack merged = merge(target, group.members(), snapshot);
        PagedIndex<Cell, UnitStack> remaining = leaving(from, members);
        Ownership updated = remaining.find(from).isEmpty() ? ownership.withoutStack(from, side) : ownership;
        if (at(target.origin()).isEmpty()) {
            updated = updated.withStack(target.origin(), side);
        }
        return new Deployment(remaining.put(Set.of(target.origin()), merged),
                locations.put(members, target.origin()), updated);
    }

    Deployment remove(UnitId id) {
        if (location(id).isEmpty()) {
            return this;
        }
        Cell origin = requireLocation(id);
        PagedIndex<Cell, UnitStack> remaining = leaving(origin, Set.of(id));
        Ownership updated = remaining.find(origin).isEmpty()
                ? ownership.withoutStack(origin, at(origin).orElseThrow().owner()) : ownership;
        return new Deployment(remaining, locations.remove(Set.of(id)), updated);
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
        return new Deployment(stacks.put(Set.of(origin), sorted), locations, ownership);
    }

    void validate(WorldMap map, WorldSnapshot snapshot) {
        ownership.validate(map, snapshot);
        stacks.entries().forEach(entry -> {
            Cell cell = entry.getKey();
            StackSite site = StackSite.at(map, cell);
            UnitStack stack = entry.getValue();
            if (!site.origin().equals(cell) || !ordered(stack.members(), snapshot.units()).equals(stack)) {
                throw new IllegalArgumentException("Неверное размещение или порядок стека " + cell);
            }
            checkSite(site, stack, snapshot);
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
        UnitStack stack = ordered(members, snapshot.units());
        checkSite(site, stack, snapshot);
        return stack;
    }

    private void checkSite(StackSite site, UnitStack stack, WorldSnapshot snapshot) {
        if (stack.members().size() > site.capacity()) {
            throw new IllegalArgumentException("Отряд не помещается целиком " + site.origin());
        }
        ownership.checkOwner(site, stack.owner());
        if (site.castle() && stack.members().stream()
                .anyMatch(id -> !require(snapshot.units(), id).type().canJoinGarrison())) {
            throw new IllegalArgumentException("Корабль нельзя разместить в замке");
        }
    }

    private static UnitStack ordered(List<UnitId> members, UnitRegistry units) {
        List<Unit> sorted = members.stream()
                .map(id -> require(units, id))
                .sorted(StackOrder.INSTANCE)
                .toList();
        Owner owner = sorted.getFirst().owner();
        if (sorted.stream().anyMatch(unit -> unit.owner() != owner)) {
            throw new IllegalArgumentException("Нельзя объединять воинов разных владельцев");
        }
        return new UnitStack(owner, sorted.stream().map(Unit::id).toList());
    }

    private static Unit require(UnitRegistry units, UnitId id) {
        return units.find(id).orElseThrow(() -> new IllegalArgumentException("В позиции нет воина " + id));
    }

    private PagedIndex<Cell, UnitStack> leaving(Cell origin, Set<UnitId> members) {
        UnitStack stack = at(origin).orElseThrow();
        List<UnitId> remaining = stack.members().stream()
                .filter(id -> !members.contains(id))
                .toList();
        if (remaining.isEmpty()) {
            return stacks.remove(Set.of(origin));
        }
        return stacks.put(Set.of(origin), new UnitStack(stack.owner(), remaining));
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Deployment that
                && stacks.equals(that.stacks) && locations.equals(that.locations) && ownership.equals(that.ownership);
    }

    @Override
    public int hashCode() {
        return Objects.hash(stacks, locations, ownership);
    }
}
