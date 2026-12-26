package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.economy.Budget;
import com.kniazkov.war.core.economy.SideEconomy;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.ruins.RuinsReward;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.ReleaseView;
import com.kniazkov.war.core.view.RuinsInspectionView;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Общая казна и размещение одной ветви, без ссылки на изменяемый мир игры. */
final class CalendarWorld implements ReleaseView {
    final Side side;
    final CalendarForces forces;
    final Map<Cell, CalendarTown> towns = new LinkedHashMap<>();
    final Set<Cell> taken = new HashSet<>();
    final Set<Integer> hired = new HashSet<>();
    final Map<Cell, RuinsReward> knownRewards = new LinkedHashMap<>();
    private final Set<Cell> acquired = new HashSet<>();
    private final WorldMap map;
    SideEconomy account;

    CalendarWorld(CalendarQuery query) {
        var facts = query.graph().facts();
        map = facts.map();
        side = query.side();
        forces = new CalendarForces(facts);
        for (var object : map.objects(MapObject.Type.CASTLE)) {
            var cell = object.origin();
            towns.put(cell, town(facts, cell, query.foreign()));
        }
        for (var object : map.objects(MapObject.Type.RUINS)) {
            var cell = object.origin();
            facts.ruins(cell).ifPresent(value -> {
                if (value == RuinsInspectionView.TAKEN) {
                    taken.add(cell);
                } else if (value instanceof RuinsInspectionView.Known known) {
                    knownRewards.put(cell, known.entry().reward());
                }
            });
        }
        account = query.foreign().map(ForeignBudget::economy).orElseGet(() -> new SideEconomy(facts.gold(),
                facts.ownCastleCells().stream().anyMatch(cell -> facts.ownCastle(cell).orElseThrow()
                        .productionBlocked())));
        query.foreign().ifPresent(foreign -> foreign.orders().keySet().forEach(this::ownTown));
        if (!active()) {
            throw new IllegalArgumentException("У оцениваемой стороны нет замков");
        }
    }

    CalendarWorld(CalendarWorld previous) {
        side = previous.side;
        map = previous.map;
        forces = new CalendarForces(previous.forces);
        towns.putAll(previous.towns);
        taken.addAll(previous.taken);
        hired.addAll(previous.hired);
        knownRewards.putAll(previous.knownRewards);
        acquired.addAll(previous.acquired);
        account = previous.account;
    }

    private static CalendarTown town(Inspection facts, Cell cell, Optional<ForeignBudget> assumption) {
        var own = facts.ownCastle(cell);
        if (own.isPresent()) {
            var view = own.orElseThrow();
            return new CalendarTown(cell, facts.observer(), view.tax(), false, view.products(), view.order());
        }
        var view = facts.castle(cell).orElseThrow();
        var order = assumption.flatMap(foreign -> Optional.ofNullable(foreign.orders().get(cell)));
        if (order.filter(value -> !view.products().contains(value.type())).isPresent()) {
            throw new IllegalArgumentException("Недоступный предполагаемый заказ");
        }
        return new CalendarTown(cell, view.owner(), view.estimatedTax(), view.knownTax().isEmpty(),
                view.products(), order);
    }

    @Override
    public WorldMap map() {
        return map;
    }

    Cell site(Cell cell) {
        return map.objectAt(cell).map(MapObject::origin).orElse(cell);
    }

    @Override
    public Optional<Owner> ownerAt(Cell cell) {
        var origin = site(cell);
        var town = towns.get(origin);
        return town == null ? forces.at(origin).stream().findFirst().map(CalendarFighter::owner)
                : Optional.of(town.owner());
    }

    @Override
    public int countAt(Cell cell) {
        return forces.at(site(cell)).size();
    }

    @Override
    public boolean ruinsTaken(Cell cell) {
        return taken.contains(site(cell));
    }

    List<CalendarTown> owned() {
        return towns.values().stream().filter(town -> town.owner() == side)
                .sorted((a, b) -> Cell.ROW_ORDER.compare(a.cell(), b.cell())).toList();
    }

    CalendarTown ownTown(Cell cell) {
        var town = towns.get(site(cell));
        if (town == null || town.owner() != side) {
            throw new IllegalArgumentException("Нет своего замка: " + cell);
        }
        return town;
    }

    boolean active() {
        return !owned().isEmpty();
    }

    boolean continues() {
        return active() && towns.values().stream().map(CalendarTown::owner).filter(Side.class::isInstance)
                .distinct().count() > 1;
    }

    Budget current() {
        return new Budget(owned().stream().mapToLong(CalendarTown::tax).sum(), forces.wages(side));
    }

    Set<Cell> estimates() {
        return owned().stream().filter(CalendarTown::estimatedTax).map(CalendarTown::cell)
                .collect(Collectors.toUnmodifiableSet());
    }

    long conditionalTax() {
        return owned().stream().filter(town -> acquired.contains(town.cell())).mapToLong(CalendarTown::tax).sum();
    }

    void capture(Cell cell, Side owner) {
        var town = towns.get(site(cell));
        if (town == null) {
            throw new IllegalArgumentException("Не указан замок");
        }
        if (town.owner() != owner) {
            if (owner == side) {
                acquired.add(town.cell());
            } else {
                acquired.remove(town.cell());
            }
            towns.put(town.cell(), town.captured(owner));
            if (town.owner() instanceof Side previous && towns.values().stream()
                    .noneMatch(other -> other.owner() == previous)) {
                forces.eliminate(previous);
            }
        }
    }

    Map<Cell, ProductionOrder> stopAll() {
        var result = new LinkedHashMap<Cell, ProductionOrder>();
        for (var town : owned()) {
            town.order().ifPresent(order -> result.put(town.cell(), order));
            towns.put(town.cell(), town.withOrder(Optional.empty()));
        }
        return Map.copyOf(result);
    }

    void review() {
        account = account.review(current());
    }
}
