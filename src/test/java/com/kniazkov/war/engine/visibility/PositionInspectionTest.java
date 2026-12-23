package com.kniazkov.war.engine.visibility;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.core.view.StackMarker;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сверяем общие отметки карты с тем, что вправе увидеть отдельный наблюдатель. */
final class PositionInspectionTest {
    private static final UnitCatalog UNITS = GameRules.current().units();
    private static final Cell HOME = new Cell(3, 8);
    private static final Cell NEUTRAL = new Cell(12, 8);
    private static final Cell CORNER = new Cell(13, 9);
    private static final Cell LIBRARY = new Cell(5, 5);
    private static final Cell NORTH = new Cell(20, 2);
    private static final Cell SOUTH = new Cell(2, 20);

    @Test
    void distinguishesEmptyCastlesFromEmptyGround() {
        var world = initial();
        Inspection red = new PositionInspection(world, Side.RED);
        assertSame(Side.RED, red.observer());
        assertSame(world.map(), red.map());
        assertEquals(HOME, red.startingCastle().orElseThrow());
        assertEquals(List.of(HOME), red.ownCastleCells());
        assertSame(Side.RED, red.ownerAt(HOME).orElseThrow());
        assertTrue(red.ownerAt(LIBRARY).isEmpty());
        assertTrue(red.stackMarkers().isEmpty());
        assertTrue(red.ownStackCells().isEmpty());
        assertEquals(35, red.ownCastle(HOME).orElseThrow().tax());
        assertTrue(red.castle(HOME).isEmpty());
        assertTrue(new PositionInspection(world, Side.BLUE).castle(HOME).orElseThrow().knownTax().isEmpty());
        for (Cell cell : List.of(NEUTRAL, new Cell(13, 8), new Cell(12, 9), CORNER)) {
            assertSame(Owner.NEUTRAL, red.ownerAt(cell).orElseThrow());
            assertSame(BagInspectionView.HIDDEN, red.bag(cell));
            assertTrue(red.castle(cell).orElseThrow().garrison().isEmpty());
        }
        assertThrows(IndexOutOfBoundsException.class, () -> red.ownerAt(new Cell(64, 0)));
    }

    @Test
    void includesAllGarrisonsExactlyOnceInRowOrder() {
        var world = initial().troops().add(UNITS.spearman(), Owner.NEUTRAL, CORNER).state()
                .troops().add(UNITS.spearman(), Owner.NEUTRAL, NEUTRAL).state()
                .troops().add(UNITS.archer(), Side.BLUE, LIBRARY).state()
                .troops().add(UNITS.knight(), Side.RED, HOME).state();
        Inspection red = new PositionInspection(world, Side.RED);
        assertEquals(List.of(new StackMarker(LIBRARY, Side.BLUE, 1, false),
                new StackMarker(HOME, Side.RED, 1, true),
                new StackMarker(NEUTRAL, Owner.NEUTRAL, 2, true)), red.stackMarkers());
        assertEquals(List.of(HOME), red.ownStackCells());
        assertEquals(List.of(LIBRARY), red.enemyStackCells());
        assertSame(Side.BLUE, red.ownerAt(LIBRARY).orElseThrow());
        assertEquals(2, red.castle(CORNER).orElseThrow().garrison().size());
        assertTrue(red.stack(CORNER).isEmpty());
        assertTrue(new PositionInspection(world, Side.BLUE).library().isEmpty());
    }

    @Test
    void separatesOrdersOnlyForTheirOwner() {
        var first = initial().troops().add(UNITS.spearman(), Side.RED, LIBRARY);
        var second = first.state().troops().add(UNITS.archer(), Side.RED, LIBRARY);
        var east = new Cell(6, 5);
        var world = second.state().troops().assign(Side.RED, Set.of(first.id()), List.of(east))
                .troops().assign(Side.RED, Set.of(second.id()), List.of(new Cell(4, 5)));
        Inspection red = new PositionInspection(world, Side.RED);
        Inspection blue = new PositionInspection(world, Side.BLUE);
        assertEquals(2, red.ownOrders().size());
        assertEquals(2, red.ownStack(LIBRARY).orElseThrow().orders().size());
        assertTrue(blue.ownUnit(first.id()).isEmpty());
        assertTrue(blue.ownOrders().isEmpty());
        assertEquals(2, blue.stack(LIBRARY).orElseThrow().types().size());
        assertEquals(List.of(new StackMarker(LIBRARY, Side.RED, 2, false)), blue.stackMarkers());
        var moved = world.troops().recordStep(Side.RED, first.id());
        Inspection next = new PositionInspection(moved, Side.RED);
        assertEquals(List.of(new StackMarker(LIBRARY, Side.RED, 1, false),
                new StackMarker(east, Side.RED, 1, false)), next.stackMarkers());
        assertEquals(1, red.stackMarkers().size());
        assertEquals(1, next.ownOrders().size());
    }

    @Test
    void hidesBagEvenFromTheReaderOfGuardedRuins() {
        var knight = initial().troops().add(UNITS.knight(), Side.RED, LIBRARY);
        var fallen = knight.state().withBonuses(knight.id(), List.of(Bonus.COMMAND_2))
                .troops().removeCasualty(knight.id(), NORTH);
        var restored = WorldState.restore(fallen.map(), fallen.snapshot());
        var world = restored.troops().add(UNITS.knight(), Side.RED, NORTH).state();
        Inspection red = new PositionInspection(world, Side.RED);
        Inspection blue = new PositionInspection(world, Side.BLUE);
        assertEquals(List.of(NORTH, NEUTRAL), red.bagCells());
        assertEquals(List.of(NORTH, SOUTH), blue.guardedRuinsCells());
        assertTrue(red.library().orElseThrow().ruins(NORTH).isPresent());
        assertTrue(red.castle(CORNER).orElseThrow().libraryEntry().isPresent());
        assertTrue(blue.library().isEmpty());
        assertTrue(blue.castle(CORNER).orElseThrow().libraryEntry().isEmpty());
        assertInstanceOf(RuinsInspectionView.Known.class, red.ruins(NORTH).orElseThrow());
        assertSame(RuinsInspectionView.UNKNOWN, blue.ruins(NORTH).orElseThrow());
        assertSame(BagInspectionView.HIDDEN, red.bag(NORTH));
        assertSame(BagInspectionView.HIDDEN, blue.bag(NORTH));
        Inspection next = new PositionInspection(world.withRuinsTaken(NORTH), Side.RED);
        assertEquals(List.of(SOUTH), next.guardedRuinsCells());
        assertSame(RuinsInspectionView.TAKEN, next.ruins(NORTH).orElseThrow());
        assertTrue(next.library().orElseThrow().ruins(NORTH).isEmpty());
        assertInstanceOf(BagInspectionView.Opened.class, next.bag(NORTH));
        assertEquals(red.bagCells(), next.bagCells());
        assertEquals(List.of(NORTH, SOUTH), red.guardedRuinsCells());
    }

    @Test
    void removesOneCastleMarkerOnlyAfterTheLastItemIsTaken() {
        var knight = initial().withCastleOwner(CORNER, Side.RED).troops().add(UNITS.knight(), Side.RED, CORNER);
        var pair = knight.state().withBonuses(knight.id(), List.of(Bonus.COMMAND_2))
                .bags().drop(Side.RED, knight.id(), Set.of(0));
        Inspection red = new PositionInspection(pair, Side.RED);
        assertEquals(List.of(NEUTRAL), red.bagCells());
        assertInstanceOf(BagInspectionView.Opened.class, red.bag(CORNER));
        assertSame(BagInspectionView.HIDDEN, new PositionInspection(pair, Side.BLUE).bag(NEUTRAL));
        var one = pair.bags().pickUp(Side.RED, knight.id(), Set.of(0));
        assertEquals(red.bagCells(), new PositionInspection(one, Side.BLUE).bagCells());
        var empty = one.bags().pickUp(Side.RED, knight.id(), Set.of(0));
        for (Side side : Side.values()) {
            Inspection next = new PositionInspection(empty, side);
            assertTrue(next.bagCells().isEmpty());
            assertSame(BagInspectionView.ABSENT, next.bag(CORNER));
        }
        assertEquals(List.of(NEUTRAL), red.bagCells());
    }

    @Test
    void sharesOnlyImmutablePublicListsAcrossObservers() {
        var world = initial().troops().add(UNITS.spearman(), Owner.NEUTRAL, NEUTRAL).state();
        Inspection red = new PositionInspection(world, Side.RED);
        List.of(Side.values()).parallelStream().forEach(side -> {
            Inspection other = new PositionInspection(world, side);
            assertSame(red.bagCells(), other.bagCells());
            assertSame(red.guardedRuinsCells(), other.guardedRuinsCells());
            assertSame(red.stackMarkers(), other.stackMarkers());
        });
        assertThrows(UnsupportedOperationException.class, () -> red.bagCells().clear());
        assertThrows(UnsupportedOperationException.class, () -> red.guardedRuinsCells().clear());
        assertThrows(UnsupportedOperationException.class, () -> red.stackMarkers().clear());
    }

    @Test
    void rejectsImpossibleMarkers() {
        assertThrows(IllegalArgumentException.class, () -> new StackMarker(LIBRARY, Owner.NEUTRAL, 1, false));
        assertThrows(IllegalArgumentException.class, () -> new StackMarker(LIBRARY, Side.RED, 9, false));
        assertThrows(IllegalArgumentException.class, () -> new StackMarker(HOME, Side.RED, 33, true));
        assertThrows(IllegalArgumentException.class, () -> new StackMarker(HOME, Side.RED, 0, true));
    }

    private static WorldState initial() {
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, NEUTRAL))
                .place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.RUINS, SOUTH))
                .place(new MapObject(MapObject.Type.RUINS, NORTH))
                .place(new MapObject(MapObject.Type.LIBRARY, LIBRARY))
                .build();
        var start = new CastleSpec(35, List.of(UNITS.spearman()));
        var prize = new CastleSpec(37, List.of(UNITS.spearman()), Optional.of(Bonus.COMMAND_1));
        var den = new RuinsSpec(UNITS.demon(), new UnitsReward(UNITS.demon(), 1));
        return new WorldState(map, Map.of(HOME, CastleState.starting(start, Side.RED),
                NEUTRAL, CastleState.neutral(prize, 3)), Map.of(SOUTH, den, NORTH, den));
    }
}
