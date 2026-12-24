package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.StackMarker;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/** Размещение и принадлежность войск. Индексы обновляются вместе со стеком и сохраняются при смене очков. */
public final class Deployment {
    /** Начальное размещение без войск. */
    public static final Deployment EMPTY = new Deployment(PagedIndex.byCell(), PagedIndex.byUnit(), Ownership.EMPTY);

    private final PagedIndex<Cell, UnitStack> stacks;
    private final PagedIndex<UnitId, Cell> locations;
    private final Ownership ownership;
    private final Map<Side, List<Cell>> enemyStackCells = new ConcurrentHashMap<>();
    private List<StackMarker> stackMarkers;

    Deployment(PagedIndex<Cell, UnitStack> stacks, PagedIndex<UnitId, Cell> locations, Ownership ownership) {
        this.stacks = stacks;
        this.locations = locations;
        this.ownership = ownership;
    }

    static Deployment initial(Map<Cell, CastleState> castles) {
        return new Deployment(EMPTY.stacks, EMPTY.locations, Ownership.initial(castles));
    }

    /**
     * {@return верхние левые клетки замков стороны в порядке обхода карты, включая замки без гарнизона}
     * @param side сторона партии
     */
    public List<Cell> castlesOf(Side side) {
        return ownership.castlesOf(side);
    }

    /**
     * {@return неизменяемый список клеток замков в порядке начала непрерывного владения}
     * @param side сторона партии
     */
    public List<Cell> castlesInCaptureOrder(Side side) {
        return ownership.captureOrder().of(side);
    }

    /** {@return неизменяемое множество владельцев хотя бы одного замка без заданного порядка} */
    public Set<Side> castleOwners() {
        return ownership.castleOwners();
    }

    /**
     * {@return клетки полевых стеков и начала замков с гарнизонами стороны в порядке обхода карты}
     * @param side сторона партии
     */
    public List<Cell> stacksOf(Side side) {
        return ownership.stacksOf(side);
    }

    /**
     * Находит полевые стеки противников один раз для каждой стороны в этом размещении.
     * @param observer сторона наблюдателя
     * @return неизменяемый список клеток в порядке строк и столбцов
     */
    public List<Cell> enemyStackCells(Side observer) {
        return enemyStackCells.computeIfAbsent(observer, ownership::enemyStackCells);
    }

    /** {@return общие для всех сторон отметки полевых стеков и гарнизонов в порядке обхода карты} */
    public synchronized List<StackMarker> stackMarkers() {
        if (stackMarkers == null) {
            stackMarkers = stacks.entries()
                    .sorted(Map.Entry.comparingByKey(Cell.ROW_ORDER))
                    .map(entry -> ownership.marker(entry.getKey(), entry.getValue()))
                    .toList();
        }
        return stackMarkers;
    }

    Optional<Owner> ownerAt(StackSite site) {
        return site.castle() ? Optional.of(castle(site.origin()).owner())
                : at(site.origin()).map(UnitStack::owner);
    }

    /**
     * {@return состояние замка в снимке}
     * @param origin верхняя левая клетка замка
     */
    public CastleState castle(Cell origin) {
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

    /**
     * {@return стек в точном порядке строя для записи позиции}
     * @param origin клетка поля или верхняя левая клетка замка
     */
    public Optional<UnitStack> at(Cell origin) {
        return stacks.find(origin);
    }

    Cell requireLocation(UnitId id) {
        return location(id).orElseThrow(() -> new IllegalArgumentException("Воин не размещён " + id));
    }

    Cell commonLocation(Side side, Set<UnitId> members) {
        return selectedLocation(side, members)
                .orElseThrow(() -> new IllegalArgumentException("Для приказа нужны воины одного своего стека"));
    }

    Optional<Cell> selectedLocation(Side side, Set<UnitId> members) {
        if (members.isEmpty() || members.size() > UnitStack.FIELD_LIMIT) {
            return Optional.empty();
        }
        return location(members.iterator().next()).filter(origin -> {
            UnitStack stack = at(origin).orElseThrow();
            return stack.owner() == side && stack.members().containsAll(members);
        });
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

    Deployment without(Side side, Set<UnitId> ids, Set<Cell> sites) {
        return new Deployment(stacks.remove(sites), locations.remove(ids), ownership.withoutStacks(side));
    }

    Deployment reorder(UnitId id, UnitRegistry units) {
        Optional<Cell> site = location(id);
        if (site.isEmpty()) {
            return this;
        }
        Cell origin = site.orElseThrow();
        UnitStack current = at(origin).orElseThrow();
        UnitStack sorted = units.orderedStack(current.members());
        return sorted.equals(current) ? this : new Deployment(stacks.put(Set.of(origin), sorted), locations, ownership);
    }

    void validate(WorldMap map, WorldSnapshot snapshot) {
        ownership.validate(map, snapshot);
        stacks.entries().forEach(entry -> {
            Cell cell = entry.getKey();
            StackSite site = StackSite.at(map, cell);
            UnitStack stack = entry.getValue();
            if (!site.origin().equals(cell) || !snapshot.units().orderedStack(stack.members()).equals(stack)) {
                throw new IllegalArgumentException("Неверное размещение или порядок стека " + cell);
            }
            site.checkStack(stack, ownership, snapshot.units());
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
        UnitStack stack = snapshot.units().orderedStack(members);
        site.checkStack(stack, ownership, snapshot.units());
        return stack;
    }

    private PagedIndex<Cell, UnitStack> leaving(Cell origin, Set<UnitId> members) {
        UnitStack stack = at(origin).orElseThrow();
        List<UnitId> remaining = stack.members().stream().filter(id -> !members.contains(id)).toList();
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
