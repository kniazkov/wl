package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.IndexedGeometry;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сравнивает упорядоченные индексы со старым обходом P03, включая повторные клетки гарнизона. */
final class UniformNeighborTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell FIRST = new Cell(2, 2);
    private static final Cell SECOND = new Cell(4, 2);
    private static final Cell CORNER = new Cell(0, 0);
    private static final Cell EDGE = new Cell(62, 62);
    private static final Cell START = new Cell(2, 4);
    private static final Cell GOAL = new Cell(7, 2);
    private static final Cell OCCUPIED = new Cell(6, 4);
    private static final Cell TEMPLE = new Cell(7, 3);
    private static final Cell BRIDGE = new Cell(10, 10);
    private static final Cell WATER = new Cell(10, 11);

    @Test
    void everyCellHasExactlyTheSameOrderedCanonicalNeighborsIncludingAliases() {
        var board = board();
        var group = group(board, START);
        var grid = grid(group);
        for (int y = 0; y < board.map().size(); y++) {
            for (int x = 0; x < board.map().size(); x++) {
                var cell = new Cell(x, y);
                assertEquals(oracle(board, cell), actual(grid, cell), "Клетка " + cell);
            }
        }
        var neighbors = actual(grid, START);
        assertTrue(neighbors.stream().filter(FIRST::equals).count() > 1);
        assertTrue(actual(grid, FIRST).stream().filter(SECOND::equals).count() > 1);
        assertEquals(actual(grid, FIRST), actual(grid, new Cell(3, 3)));
        assertEquals(actual(grid, EDGE), actual(grid, new Cell(63, 63)));
        assertTrue(actual(grid, CORNER).size() < actual(grid, FIRST).size());
    }

    @Test
    void repeatedBufferUseDoesNotMixNeighborsAndUnprovenTransitionFallsBack() {
        var board = board();
        var group = group(board, START);
        var grid = grid(group);
        for (var cell : List.of(START, FIRST, new Cell(3, 3), CORNER, EDGE, START)) {
            assertEquals(oracle(board, cell), actual(grid, cell));
        }
        var unproven = new TravelParty.UniformPace(MovementProfile.LAND, 1, 0);
        assertTrue(new UniformRouteSearch(new RouteCells(group, GOAL, false), Kind.TRAVEL,
                Set.of(), unproven).find().isEmpty());
    }

    @Test
    void pathsFromAdjacentCastlesAndTheirRingMatchGeneralOracle() {
        var board = board();
        for (var origin : List.of(FIRST, SECOND, START, GOAL, CORNER)) {
            var group = group(board, origin);
            for (var target : List.of(FIRST, SECOND, START, GOAL, TEMPLE, BRIDGE)) {
                var previous = List.of(TEMPLE, OCCUPIED, new Cell(5, 4));
                var general = new RouteSearch(group, target, Kind.TRAVEL, previous).findGeneral();
                assertEquals(general, new RouteSearch(group, target, Kind.TRAVEL, previous).find());
                var forecast = new RouteSchedule(group).forecast(target, previous);
                if (forecast.status() == RouteForecast.Status.REACHED && !board.adjacent(origin, target)) {
                    assertEquals(general, forecast.path());
                }
            }
        }
    }

    @Test
    void sharedGeometryMatchesOldGridOnEveryCellAndDoesNotForceOptIn() {
        for (int size : List.of(64, 128, 256)) {
            var base = board(size);
            var indexed = new TestBoard(base.map(), base.stacks(), true);
            var oldGrid = grid(group(base, START));
            var newGrid = grid(group(indexed, START));
            var geometry = base.map().indexedGeometry().orElseThrow();
            assertNotSame(geometry.cell(0), oldGrid.cell(0));
            assertSame(geometry.cell(0), newGrid.cell(0));
            for (int index = 0; index < geometry.count(); index++) {
                var cell = geometry.cell(index);
                assertEquals(actual(oldGrid, cell), actual(newGrid, cell), "Клетка " + cell);
            }
        }
    }

    @Test
    void sharedGeometryDoesNotCarryOccupancyOrMovementBetweenRequests() {
        var base = board(64);
        var indexed = new TestBoard(base.map(), base.stacks(), true);
        var previous = List.of(OCCUPIED, TEMPLE);
        var before = new RouteSchedule(group(indexed, START)).forecast(GOAL, previous);
        assertEquals(new RouteSchedule(group(base, START)).forecast(GOAL, previous), before);
        var after = new TestBoard(base.map(), Map.of(), true);
        var retired = group(after, START);
        var changed = new RouteGroup(after, Side.RED, START,
                List.of(retired.units().getFirst().withRemainingMovement(0)));
        var fallback = new TestBoard(base.map(), Map.of(), false);
        assertEquals(new RouteSchedule(new RouteGroup(fallback, Side.RED, START, changed.units()))
                .forecast(GOAL, previous), new RouteSchedule(changed).forecast(GOAL, previous));
        assertSame(indexed.canonicalGeometry().orElseThrow(), after.canonicalGeometry().orElseThrow());
    }

    private static List<Cell> oracle(RouteBoard board, Cell cell) {
        var result = new ArrayList<Cell>();
        board.neighbors(cell).forEach(next -> result.add(board.site(next)));
        return result;
    }

    private static List<Cell> actual(UniformRouteGrid grid, Cell cell) {
        var result = new ArrayList<Cell>();
        int count = grid.neighbors(grid.index(cell));
        for (int index = 0; index < count; index++) {
            result.add(grid.cell(grid.neighbor(index)));
        }
        return result;
    }

    private static UniformRouteGrid grid(RouteGroup group) {
        var pace = new TravelParty(TYPES, group.units()).uniformPace().orElseThrow();
        return new UniformRouteGrid(new RouteCells(group, GOAL, false), pace, Set.of());
    }

    private static RouteGroup group(RouteBoard board, Cell origin) {
        var knight = new Unit(new UnitId(1), TYPES.knight(), Side.RED);
        return new RouteGroup(board, Side.RED, origin, List.of(knight));
    }

    private static TestBoard board() {
        return board(64);
    }

    private static TestBoard board(int size) {
        var map = new WorldMapBuilder(size);
        for (var terrain : Terrain.values()) {
            map.terrain(new Cell(15 + terrain.ordinal(), 13), terrain);
        }
        map.terrain(BRIDGE, Terrain.RIVER).bridge(BRIDGE).terrain(WATER, Terrain.WATER);
        for (var cell : List.of(FIRST, SECOND, CORNER, new Cell(size - 2, size - 2))) {
            map.place(new MapObject(MapObject.Type.CASTLE, cell));
        }
        map.place(new MapObject(MapObject.Type.TEMPLE, TEMPLE));
        var full = new ArrayList<Unit>();
        for (int id = 2; id < 10; id++) {
            full.add(new Unit(new UnitId(id), TYPES.spearman(), Side.RED));
        }
        return new TestBoard(map.build(), Map.of(OCCUPIED, List.copyOf(full)), false);
    }

    private record TestBoard(WorldMap map, Map<Cell, List<Unit>> stacks, boolean indexed) implements RouteBoard {
        @Override
        public Optional<IndexedGeometry> canonicalGeometry() {
            return indexed ? map.indexedGeometry() : Optional.empty();
        }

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
            return SECOND.equals(site(cell));
        }

        @Override
        public List<Unit> units(Cell cell) {
            return stacks.getOrDefault(site(cell), List.of());
        }
    }
}
