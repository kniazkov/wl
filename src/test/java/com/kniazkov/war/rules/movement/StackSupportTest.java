package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сверяет опору и фактических погибших с исходной потоковой реализацией правил. */
final class StackSupportTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell WATER = new Cell(2, 2);
    private static final Cell MOUNTAIN = new Cell(3, 2);
    private static final Cell BRIDGE = new Cell(4, 2);
    private static final Cell CASTLE = new Cell(5, 2);
    private static final Cell RUIN = new Cell(7, 2);
    private static final Unit KNIGHT = unit(1, TYPES.knight()).withRemainingMovement(0);
    private static final Unit FLIGHT = unit(2, TYPES.knight()).withBonuses(List.of(Bonus.FLIGHT));
    private static final Unit FLYER = unit(3, TYPES.pegasus()).withRemainingMovement(0);
    private static final Unit SHIP = unit(4, TYPES.ship()).withRemainingMovement(0);
    private static final Unit FOOT = unit(5, TYPES.spearman());
    private static final Unit SECOND_KNIGHT = unit(6, TYPES.knight()).withBonuses(List.of(Bonus.INVULNERABILITY));
    private static final List<Unit> CHOICES = List.of(KNIGHT, FLIGHT, FLYER, SHIP, FOOT, SECOND_KNIGHT);

    @Test
    void allOrderedSmallCompositionsAndTheirSplitsMatchOriginalOnEveryTerrain() {
        var map = map();
        for (var cell : places()) {
            combinations(map, cell, new ArrayList<>(), 4);
            for (var unit : TYPES.all()) {
                var member = unit(17, unit);
                assertEquals(legacy(map, cell, List.of(member)).isEmpty(),
                        StackSupport.INSTANCE.supported(map, TYPES, cell, member));
            }
        }
    }

    private static void combinations(WorldMap map, Cell cell, List<Unit> units, int depth) {
        compare(map, cell, units);
        if (depth > 0) {
            for (var unit : CHOICES) {
                units.add(unit);
                combinations(map, cell, units, depth - 1);
                units.removeLast();
            }
        }
    }

    @Test
    void removalOfLastCarrierFlightAndDuplicateKnightsPreservesLossIdentityAndOrder() {
        var map = map();
        var group = List.of(SECOND_KNIGHT, FOOT, KNIGHT, FLYER, SHIP);
        assertEquals(List.of(), StackSupport.INSTANCE.unsupported(map, TYPES, WATER, group));
        var noShip = group.subList(0, 4);
        assertEquals(List.of(SECOND_KNIGHT, FOOT, KNIGHT),
                StackSupport.INSTANCE.unsupported(map, TYPES, WATER, noShip));
        assertEquals(List.of(FOOT), StackSupport.INSTANCE.unsupported(map, TYPES, MOUNTAIN,
                List.of(FOOT, KNIGHT, FLYER)));
        assertEquals(List.of(KNIGHT, KNIGHT), StackSupport.INSTANCE.unsupported(map, TYPES, MOUNTAIN,
                List.of(KNIGHT, FLYER, KNIGHT)));
        assertEquals(List.of(), StackSupport.INSTANCE.unsupported(map, TYPES, MOUNTAIN,
                List.of(SECOND_KNIGHT, FOOT, FLIGHT)));
        var lost = StackSupport.INSTANCE.unsupported(map, TYPES, MOUNTAIN, List.of(SECOND_KNIGHT, FOOT));
        assertSame(SECOND_KNIGHT, lost.getFirst());
        assertSame(FOOT, lost.getLast());
        assertThrows(UnsupportedOperationException.class, lost::clear);
    }

    @Test
    void fullAndOversizedCompositionsKeepSupportIndependentOfCapacity() {
        var map = map();
        var full = new ArrayList<>(Collections.nCopies(7, FOOT));
        full.add(SHIP);
        compare(map, WATER, full);
        compare(map, MOUNTAIN, full);
        full.addAll(Collections.nCopies(25, KNIGHT));
        compare(map, WATER, full);
        compare(map, MOUNTAIN, full);
        full.remove(SHIP);
        compare(map, WATER, full);
        full.add(FLIGHT);
        compare(map, MOUNTAIN, full);
        compare(map, BRIDGE, full);
    }

    @Test
    void routeBoardChecksBothPartsWithoutCountingARepeatedKnightOnlyOnce() {
        var map = map();
        for (var site : List.of(WATER, MOUNTAIN, BRIDGE, CASTLE, RUIN)) {
            var board = new TestBoard(map, List.of(KNIGHT, FLYER));
            assertEquals(legacy(map, site, List.of(KNIGHT, FLYER, KNIGHT)).isEmpty(),
                    board.supports(site, List.of(KNIGHT)));
            assertEquals(legacy(map, site, List.of(KNIGHT, FLYER, SHIP, FOOT)).isEmpty(),
                    board.supports(site, List.of(SHIP, FOOT)));
            assertTrue(board.supports(site, List.of(FLIGHT)));
            assertFalse(new TestBoard(map, List.of(KNIGHT)).supports(MOUNTAIN, List.of(FOOT)));
        }
    }

    private static void compare(WorldMap map, Cell cell, List<Unit> units) {
        var expected = legacy(map, cell, units);
        var actual = StackSupport.INSTANCE.unsupported(map, TYPES, cell, units);
        assertEquals(expected, actual);
        for (int index = 0; index < actual.size(); index++) {
            assertSame(expected.get(index), actual.get(index));
        }
        assertEquals(expected.isEmpty(), StackSupport.INSTANCE.supported(map, TYPES, cell, units));
        for (int split = 0; split <= units.size(); split++) {
            assertEquals(expected.isEmpty(), StackSupport.INSTANCE.supported(map, TYPES, cell,
                    units.subList(0, split), units.subList(split, units.size())));
        }
        if (units.size() == 1) {
            assertEquals(expected.isEmpty(), StackSupport.INSTANCE.supported(map, TYPES, cell, units.getFirst()));
        }
    }

    private static List<Unit> legacy(WorldMap map, Cell cell, List<Unit> remaining) {
        if (map.hasGround(cell) || remaining.isEmpty()) {
            return List.of();
        }
        if (map.waterway(cell) && remaining.stream().anyMatch(unit -> unit.type() == TYPES.ship())) {
            return List.of();
        }
        if (remaining.stream().anyMatch(unit -> unit.bonuses().contains(Bonus.FLIGHT))) {
            return List.of();
        }
        boolean carried = remaining.stream().filter(unit -> unit.type() == TYPES.knight()).count() == 1
                && remaining.stream().anyMatch(unit -> unit.type().canFly());
        return remaining.stream().filter(unit -> !unit.type().canFly())
                .filter(unit -> !carried || unit.type() != TYPES.knight()).toList();
    }

    private static List<Cell> places() {
        var result = new ArrayList<Cell>(List.of(WATER, MOUNTAIN, BRIDGE, CASTLE, new Cell(6, 3), RUIN));
        for (var terrain : Terrain.values()) {
            result.add(new Cell(10 + terrain.ordinal(), 10));
        }
        return result;
    }

    private static WorldMap map() {
        var map = new WorldMapBuilder(64).terrain(WATER, Terrain.WATER).terrain(MOUNTAIN, Terrain.MOUNTAINS)
                .terrain(BRIDGE, Terrain.RIVER).bridge(BRIDGE)
                .place(new MapObject(MapObject.Type.CASTLE, CASTLE))
                .place(new MapObject(MapObject.Type.RUINS, RUIN));
        for (var terrain : Terrain.values()) {
            map.terrain(new Cell(10 + terrain.ordinal(), 10), terrain);
        }
        return map.build();
    }

    private static Unit unit(int id, UnitType type) {
        return new Unit(new UnitId(id), type, Side.RED);
    }

    private record TestBoard(WorldMap map, List<Unit> stack) implements RouteBoard {
        @Override
        public UnitCatalog catalog() {
            return TYPES;
        }

        @Override
        public boolean library(Side side) {
            return false;
        }

        @Override
        public boolean bagPresent(Cell cell) {
            return false;
        }

        @Override
        public boolean guarded(Cell cell) {
            return false;
        }

        @Override
        public boolean hostile(Cell cell, Side side) {
            return false;
        }

        @Override
        public List<Unit> units(Cell cell) {
            return stack;
        }
    }
}
