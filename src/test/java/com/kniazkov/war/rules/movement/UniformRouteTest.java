package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.command.OrderGoal.Kind;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет точный путь P03, включая прежний выбор при равенстве стоимости. */
final class UniformRouteTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell START = new Cell(4, 10);
    private static final Cell GOAL = new Cell(17, 10);
    private static final Cell CITY = new Cell(20, 10);
    private static final Cell TEMPLE = new Cell(9, 9);
    private static final Cell LIBRARY = new Cell(10, 11);
    private static final Cell RUIN = new Cell(12, 10);
    private static final Cell BRIDGE = new Cell(7, 10);
    private static final Cell SEA = new Cell(7, 12);

    @Test
    void equalRoutesKeepExactWitnessWithPreviousPathAndBenefit() {
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.TEMPLE, TEMPLE))
                .place(new MapObject(MapObject.Type.LIBRARY, LIBRARY))
                .place(new MapObject(MapObject.Type.CASTLE, CITY)).build();
        var knight = unit(1, TYPES.knight()).withRemainingMovement(1);
        var group = group(map, START, List.of(knight), Map.of(), Set.of(CITY), Set.of());
        var baseline = compare(group, GOAL, Kind.TRAVEL, List.of());
        assertFalse(baseline.isEmpty());
        var oldRoute = List.of(new Cell(5, 11), new Cell(6, 11), new Cell(7, 11), new Cell(8, 11), LIBRARY);
        var preferred = compare(group, GOAL, Kind.TRAVEL, oldRoute);
        assertTrue(preferred.contains(LIBRARY));
        compare(group, CITY, Kind.TRAVEL, oldRoute);
        compare(group, GOAL, Kind.TRAVEL, baseline);
    }

    @Test
    void randomGroundAndFlightPathsMatchExactlyForUniformGroups() {
        for (int seed : List.of(11, 29, 41)) {
            var map = terrain(seed);
            for (var members : groups()) {
                var group = group(map, START, members, Map.of(), Set.of(CITY), Set.of(RUIN));
                compare(group, GOAL, Kind.TRAVEL, List.of(new Cell(5, 10), BRIDGE));
                compare(group, CITY, Kind.TRAVEL, List.of());
            }
        }
    }

    private static List<List<Unit>> groups() {
        var result = new ArrayList<List<Unit>>();
        for (var type : List.of(TYPES.spearman(), TYPES.archer(), TYPES.orc(), TYPES.catapult(), TYPES.griffin())) {
            result.add(List.of(unit(1, type).withRemainingMovement(1)));
        }
        result.add(List.of(unit(1, TYPES.spearman()), unit(2, TYPES.spearman())));
        result.add(List.of(unit(1, TYPES.knight()).withRemainingMovement(0), unit(2, TYPES.griffin())));
        result.add(List.of(unit(1, TYPES.knight()).withBonuses(List.of(Bonus.FLIGHT, Bonus.MOVEMENT))));
        return result;
    }

    @Test
    void boardingShipAndPassengerAndOccupancyKeepTheOriginalPath() {
        var map = new WorldMapBuilder(64);
        for (int x = 5; x <= 16; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var ship = unit(2, TYPES.ship());
        var passenger = unit(1, TYPES.spearman()).withRemainingMovement(0);
        var berth = new Cell(7, 10);
        var board = map.build();
        var sailing = group(board, berth, List.of(passenger, ship), Map.of(), Set.of(), Set.of());
        compare(sailing, new Cell(16, 10), Kind.TRAVEL, List.of());
        var marching = group(board, START, List.of(passenger), Map.of(berth, List.of(ship)), Set.of(), Set.of());
        compare(marching, berth, Kind.APPROACH, List.of());
        var full = new ArrayList<Unit>();
        for (int i = 3; i < 11; i++) {
            full.add(unit(i, TYPES.spearman()));
        }
        var crowded = group(board, START, List.of(passenger), Map.of(new Cell(6, 9), full), Set.of(), Set.of());
        assertFalse(compare(crowded, GOAL, Kind.TRAVEL, List.of(new Cell(6, 9))).contains(new Cell(6, 9)));
    }

    @Test
    void passengerForecastKeepsOriginalRouteAndRealPaymentOfAttack() {
        var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, CITY)).build();
        var knight = unit(1, TYPES.knight()).withRemainingMovement(0);
        var griffin = unit(2, TYPES.griffin()).withRemainingMovement(7);
        var members = List.of(knight, griffin);
        var group = group(map, START, members, Map.of(), Set.of(CITY), Set.of());
        var route = compare(group, CITY, Kind.TRAVEL, List.of());
        var forecast = new RouteSchedule(group).forecast(CITY, List.of());
        assertEquals(RouteForecast.Status.REACHED, forecast.status());
        assertEquals(route, forecast.path());
        assertEquals(RouteForecast.Action.ATTACK, forecast.lastStep().orElseThrow().action());
        var order = new MoveOrder(1, Side.RED, Set.of(knight.id(), griffin.id()), route, 0);
        int delay = TravelTime.delay(map, TYPES, members, order, true).orElseThrow();
        assertEquals(delay, forecast.arrival().orElseThrow().round());
        assertEquals(delay, forecast.stops().size());
    }

    @Test
    void unequalIndividualPointsFallbackAndInterruptionStillWork() {
        var map = terrain(41);
        var first = unit(1, TYPES.spearman()).withRemainingMovement(1);
        var second = unit(2, TYPES.spearman()).withRemainingMovement(10);
        var mixed = group(map, START, List.of(first, second), Map.of(), Set.of(CITY), Set.of(RUIN));
        assertTrue(new TravelParty(TYPES, mixed.units()).uniformPace().isEmpty());
        compare(mixed, GOAL, Kind.TRAVEL, List.of());
        var single = group(map, START, List.of(first), Map.of(), Set.of(CITY), Set.of(RUIN));
        var unknown = new TravelParty.UniformPace(MovementProfile.LAND, 1, 0);
        assertTrue(new UniformRouteSearch(new RouteCells(single, GOAL, false), Kind.TRAVEL, Set.of(), unknown)
                .find().isEmpty());
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class,
                    () -> new RouteSearch(single, GOAL, Kind.TRAVEL, List.of()).find());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void oldObjectQueueRejectsTiesAndImprovesEarlierLabelsWithoutChangingWitness() {
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.TEMPLE, TEMPLE))
                .place(new MapObject(MapObject.Type.LIBRARY, LIBRARY)).build();
        var group = group(map, START, List.of(unit(1, TYPES.knight())), Map.of(), Set.of(), Set.of());
        var previous = Set.of(new Cell(5, 11), new Cell(6, 11), new Cell(7, 11), new Cell(8, 11), LIBRARY);
        var rules = new RouteCells(group, GOAL, false);
        var pace = new TravelParty(TYPES, group.units()).uniformPace().orElseThrow();
        var legacy = new LegacyUniformRouteSearch(rules, Kind.TRAVEL, previous, pace);
        assertEquals(legacy.find(), new UniformRouteSearch(rules, Kind.TRAVEL, previous, pace).find());
        var counts = legacy.counts();
        assertTrue(counts.rejected() > 0);
        assertTrue(counts.improved() > 0);
        assertTrue(counts.stale() > 0);
    }

    private static List<Cell> compare(RouteGroup group, Cell target, Kind kind, List<Cell> previous) {
        var expected = new RouteSearch(group, target, kind, previous).findGeneral();
        var actual = new RouteSearch(group, target, kind, previous).find();
        assertEquals(expected, actual);
        var pace = new TravelParty(TYPES, group.units()).uniformPace();
        if (pace.isPresent()) {
            boolean approach = kind == Kind.APPROACH || group.board().hostile(target, group.side())
                    || group.board().guarded(target);
            var fast = new UniformRouteSearch(new RouteCells(group, target, approach), kind,
                    Set.copyOf(previous), pace.orElseThrow());
            assertEquals(Optional.of(expected), fast.find());
            var legacy = new LegacyUniformRouteSearch(new RouteCells(group, target, approach), kind,
                    Set.copyOf(previous), pace.orElseThrow());
            assertEquals(Optional.of(expected), legacy.find());
            var workspace = new UniformWorkspace(group.board().map().size() * group.board().map().size());
            var arena = new UniformArenaSearch(new RouteCells(group, target, approach), kind,
                    Set.copyOf(previous), pace.orElseThrow(), workspace).find();
            assertEquals(UniformArenaSearch.Status.COMPLETE, arena.status());
            assertEquals(expected, arena.route());
        }
        return actual;
    }

    private static Unit unit(int id, UnitType type) {
        return new Unit(new UnitId(id), type, Side.RED);
    }

    private static RouteGroup group(WorldMap map, Cell from, List<Unit> units, Map<Cell, List<Unit>> others,
                                    Set<Cell> enemies, Set<Cell> guards) {
        return new RouteGroup(new TestBoard(map, others, enemies, guards), Side.RED, from, units);
    }

    private static WorldMap terrain(int seed) {
        var random = new Random(seed);
        var builder = new WorldMapBuilder(64);
        for (int x = 0; x < 64; x++) {
            for (int y = 0; y < 64; y++) {
                var cell = new Cell(x, y);
                var terrain = x > 23 || y < 5 || y > 15 ? Terrain.MOUNTAINS
                        : Terrain.values()[random.nextInt(Terrain.values().length)];
                builder.terrain(cell, terrain);
            }
        }
        return builder.terrain(START, Terrain.PLAIN).terrain(GOAL, Terrain.PLAIN).terrain(SEA, Terrain.WATER)
                .terrain(BRIDGE, Terrain.RIVER).bridge(BRIDGE)
                .terrain(new Cell(5, 10), Terrain.FOREST).road(new Cell(5, 10))
                .place(new MapObject(MapObject.Type.CASTLE, CITY))
                .place(new MapObject(MapObject.Type.TEMPLE, TEMPLE))
                .place(new MapObject(MapObject.Type.LIBRARY, LIBRARY))
                .place(new MapObject(MapObject.Type.RUINS, RUIN)).build();
    }

    private record TestBoard(WorldMap map, Map<Cell, List<Unit>> stacks, Set<Cell> enemies,
                             Set<Cell> guards) implements RouteBoard {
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
            return guards.contains(cell);
        }

        @Override
        public boolean hostile(Cell cell, Side side) {
            return enemies.contains(site(cell));
        }

        @Override
        public List<Unit> units(Cell cell) {
            return stacks.getOrDefault(site(cell), List.of());
        }
    }
}
