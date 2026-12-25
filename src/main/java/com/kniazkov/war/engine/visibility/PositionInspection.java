package com.kniazkov.war.engine.visibility;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.CastleInspectionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OrderView;
import com.kniazkov.war.core.view.OwnCastleView;
import com.kniazkov.war.core.view.OwnStackView;
import com.kniazkov.war.core.view.OwnUnitView;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.core.view.StackInspectionView;
import com.kniazkov.war.core.view.StackMarker;
import com.kniazkov.war.core.view.TaxView;
import com.kniazkov.war.core.view.library.LibraryView;
import com.kniazkov.war.engine.state.Bags;
import com.kniazkov.war.engine.state.Castles;
import com.kniazkov.war.engine.state.Troops;
import com.kniazkov.war.engine.state.WorldState;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/** Отбирает сведения для осмотра карты без передачи игроку полного состояния мира. */
public final class PositionInspection implements Inspection {
    private final WorldState world;
    private final Side observer;
    private final Troops troops;
    private final Castles castles;
    private final Bags bags;
    private final TaxView taxes;
    private final Optional<LibraryView> library;
    private List<Cell> ownCastleCells;
    private List<Cell> ownStackCells;
    private List<OrderView> ownOrders;

    /**
     * Фиксирует доступ к налогам и справочнику на момент осмотра.
     * @param world неизменяемая позиция
     * @param observer сторона, от лица которой выполняются все запросы
     */
    public PositionInspection(WorldState world, Side observer) {
        this.world = Objects.requireNonNull(world, "world");
        this.observer = Objects.requireNonNull(observer, "observer");
        troops = world.troops();
        castles = world.castles();
        bags = world.bags();
        taxes = castles.taxes(observer);
        library = world.library(observer);
    }

    @Override
    public Side observer() {
        return observer;
    }

    @Override
    public long gold() {
        return world.economy().of(observer).gold();
    }

    @Override
    public WorldMap map() {
        return world.map();
    }

    @Override
    public Optional<Owner> ownerAt(Cell cell) {
        return troops.ownerAt(cell);
    }

    @Override
    public List<StackMarker> stackMarkers() {
        return world.snapshot().deployment().stackMarkers();
    }

    @Override
    public Optional<Cell> startingCastle() {
        return castles.startingCastle(observer);
    }

    @Override
    public synchronized List<Cell> ownCastleCells() {
        if (ownCastleCells == null) {
            ownCastleCells = world.snapshot().deployment().castlesOf(observer);
        }
        return ownCastleCells;
    }

    @Override
    public Optional<OwnCastleView> ownCastle(Cell cell) {
        return castleOrigin(cell).flatMap(origin -> {
            var castle = castles.at(origin);
            if (castle.owner() != observer) {
                return Optional.empty();
            }
            var spec = castle.spec();
            return Optional.of(new OwnCastleView(origin, spec.tax(), castle.fortification(),
                    spec.products(), castle.order(), world.economy().of(observer).productionBlocked()));
        });
    }

    @Override
    public synchronized List<Cell> ownStackCells() {
        if (ownStackCells == null) {
            ownStackCells = world.snapshot().deployment().stacksOf(observer);
        }
        return ownStackCells;
    }

    @Override
    public Optional<OwnStackView> ownStack(Cell cell) {
        return troops.stackAt(cell)
                .filter(stack -> stack.owner() == observer)
                .map(stack -> {
                    var orders = world.snapshot().orders().forStack(stack);
                    return new OwnStackView(origin(stack.members()), units(stack).toList(), orders);
                });
    }

    @Override
    public Optional<OwnUnitView> ownUnit(UnitId id) {
        return world.unit(id)
                .filter(unit -> unit.owner() == observer)
                .flatMap(unit -> troops.location(id)
                        .map(cell -> new OwnUnitView(unit, cell, world.snapshot().orders().orderOf(id))));
    }

    @Override
    public synchronized List<OrderView> ownOrders() {
        if (ownOrders == null) {
            ownOrders = world.snapshot().orders().queue(observer).stream()
                    .map(order -> new OrderView(origin(order.members()), order))
                    .toList();
        }
        return ownOrders;
    }

    @Override
    public List<Cell> enemyStackCells() {
        return world.snapshot().deployment().enemyStackCells(observer);
    }

    @Override
    public Optional<StackInspectionView> stack(Cell cell) {
        return troops.fieldStackAt(cell).flatMap(stack -> {
            if (stack.owner() instanceof Side owner && owner != observer) {
                return Optional.of(new StackInspectionView(cell, owner, types(stack)));
            }
            return Optional.empty();
        });
    }

    @Override
    public Optional<CastleInspectionView> castle(Cell cell) {
        return castleOrigin(cell).flatMap(this::inspectCastle);
    }

    @Override
    public List<Cell> bagCells() {
        return world.sites().bagCells();
    }

    @Override
    public BagInspectionView bag(Cell cell) {
        return bags.inspect(observer, cell);
    }

    @Override
    public Optional<LibraryView> library() {
        return library;
    }

    @Override
    public List<Cell> guardedRuinsCells() {
        return world.sites().guardedRuinsCells();
    }

    @Override
    public Optional<RuinsInspectionView> ruins(Cell cell) {
        return world.map().objectAt(cell)
                .filter(object -> object.type() == MapObject.Type.RUINS)
                .map(object -> inspectRuins(object.origin()));
    }

    private RuinsInspectionView inspectRuins(Cell site) {
        if (world.ruinsTaken(site)) {
            return RuinsInspectionView.TAKEN;
        }
        return library.flatMap(book -> book.ruins(site))
                .<RuinsInspectionView>map(RuinsInspectionView.Known::new)
                .orElse(RuinsInspectionView.UNKNOWN);
    }

    private Optional<Cell> castleOrigin(Cell cell) {
        return world.map().objectAt(cell)
                .filter(object -> object.type() == MapObject.Type.CASTLE)
                .map(MapObject::origin);
    }

    private Optional<CastleInspectionView> inspectCastle(Cell origin) {
        var castle = castles.at(origin);
        if (castle.owner() == observer) {
            return Optional.empty();
        }
        var garrison = troops.stackAt(origin).map(this::types).orElse(List.of());
        return Optional.of(new CastleInspectionView(origin, castle.owner(), castle.fortification(),
                garrison, castle.spec().products(), taxes.knownAt(origin),
                library.flatMap(book -> book.castle(origin))));
    }

    private List<UnitType> types(UnitStack stack) {
        return units(stack).map(Unit::type).toList();
    }

    private Cell origin(Collection<UnitId> members) {
        // Участники стека или одного приказа всегда занимают одно место.
        return troops.location(members.iterator().next()).orElseThrow();
    }

    private Stream<Unit> units(UnitStack stack) {
        return stack.members().stream().map(id -> world.unit(id).orElseThrow());
    }
}
