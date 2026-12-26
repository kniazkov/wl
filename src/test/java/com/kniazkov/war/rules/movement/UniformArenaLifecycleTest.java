package com.kniazkov.war.rules.movement;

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
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет реальную границу аренды P03, отмену и полный повтор прежнего поиска. */
final class UniformArenaLifecycleTest {
    private static final Cell START = new Cell(4, 10);
    private static final Cell TARGET = new Cell(17, 10);
    private static final Cell TEMPLE = new Cell(9, 9);
    private static final Unit KNIGHT = new Unit(new UnitId(1), UnitCatalog.V1.knight(), Side.RED);

    @Test
    void tinyArenaOverflowRestartsRealUniformSearchFromOriginAndClearsWorkspace() {
        var map = map();
        try (var pool = new UniformWorkspacePool(map, 1, 2)) {
            var raw = board(map, null, () -> { });
            var expected = search(raw).find();
            assertFalse(expected.isEmpty());
            var reused = board(map, pool, () -> { });
            var actual = search(reused).find();
            assertEquals(expected, actual);
            // Дополнительные запросы о клетках происходят в прерванной попытке,
            // после которой прежний поиск заново читает начало маршрута.
            assertTrue(reused.queries() > raw.queries());
            var workspace = pool.acquire(map);
            assertClean(workspace);
            pool.release(workspace);
            assertEquals(expected, search(reused).find());
            assertEquals(expected, actual);
        }
    }

    @Test
    void arenaReturnsExplicitOverflowAndUnprovenRatherThanPartialRoute() {
        var map = map();
        var group = group(board(map, null, () -> { }));
        var rules = new RouteCells(group, TARGET, false);
        var pace = new TravelParty(UnitCatalog.V1, group.units()).uniformPace().orElseThrow();
        var tiny = new UniformWorkspace(map.size() * map.size(), 2);
        var overflow = new UniformArenaSearch(rules, Kind.TRAVEL, Set.of(TEMPLE), pace, tiny).find();
        assertEquals(UniformArenaSearch.Status.OVERFLOW, overflow.status());
        assertTrue(overflow.route().isEmpty());
        assertEquals(2, tiny.arena().rows());
        tiny.reset();
        var unavailable = new TravelParty.UniformPace(MovementProfile.LAND, 1, 0);
        var unknown = new UniformArenaSearch(rules, Kind.TRAVEL, Set.of(), unavailable, tiny).find();
        assertEquals(UniformArenaSearch.Status.UNPROVEN, unknown.status());
        assertTrue(unknown.route().isEmpty());
        assertTrue(new UniformRouteSearch(rules, Kind.TRAVEL, Set.of(), unavailable).find().isEmpty());
        tiny.reset();
        assertClean(tiny);
    }

    @Test
    void fullAttemptCancellationAndExceptionReleaseArenaAndDoNotRunFallback() {
        var map = map();
        try (var pool = new UniformWorkspacePool(map, 1)) {
            var workspace = pool.acquire(map);
            var arena = workspace.arena();
            pool.release(workspace);
            var cancelled = board(map, pool, () -> Thread.currentThread().interrupt());
            try {
                assertThrows(CancellationException.class, () -> search(cancelled).find());
            } finally {
                Thread.interrupted();
            }
            assertReturned(pool, map, workspace, arena);
            var failed = board(map, pool, () -> {
                throw new IllegalStateException("Проверка ошибки арены");
            });
            assertThrows(IllegalStateException.class, () -> search(failed).find());
            assertReturned(pool, map, workspace, arena);
            assertEquals(search(board(map, null, () -> { })).find(), search(board(map, pool, () -> { })).find());
        }
    }

    @Test
    void independentLeasesAndClosedPoolRetainNoArenaHistory() {
        var map = map();
        try (var pool = new UniformWorkspacePool(map, 2);
             var other = new UniformWorkspacePool(map, 1)) {
            var first = pool.acquire(map);
            var second = pool.acquire(map);
            var separate = other.acquire(map);
            assertNotSame(first.arena(), second.arena());
            assertNotSame(first.arena(), separate.arena());
            assertTrue(first.arena().accept(0, 0, 1, 2, 3, 4));
            assertEquals(0, second.arena().rows());
            assertEquals(0, separate.arena().rows());
            assertNull(pool.acquire(map));
            assertNull(pool.acquire(map()));
            other.release(separate);
            pool.release(second);
            pool.close();
            pool.release(first);
            assertClean(first);
            assertEquals(0, pool.retained());
            assertNull(pool.acquire(map));
        }
    }

    private static void assertReturned(UniformWorkspacePool pool, WorldMap map, UniformWorkspace expected,
                                       UniformArena arena) {
        var reused = pool.acquire(map);
        assertSame(expected, reused);
        assertSame(arena, reused.arena());
        assertClean(reused);
        pool.release(reused);
    }

    private static void assertClean(UniformWorkspace workspace) {
        var arena = workspace.arena();
        assertEquals(0, arena.rows());
        assertTrue(arena.heap().isEmpty());
        for (int index = 0; index < workspace.costs().length; index++) {
            assertEquals(0, arena.best(index));
            assertEquals(0, workspace.costs()[index]);
            assertEquals(0, workspace.benefits()[index]);
            assertEquals(0, workspace.overlaps()[index]);
            assertNull(workspace.best()[index]);
        }
    }

    private static WorldMap map() {
        return new WorldMapBuilder(256).terrain(new Cell(5, 10), Terrain.FOREST)
                .place(new MapObject(MapObject.Type.TEMPLE, TEMPLE)).build();
    }

    private static WorkspaceTestBoard board(WorldMap map, UniformWorkspacePool pool, Runnable onSearch) {
        return new WorkspaceTestBoard(map, pool, Set.of(), onSearch);
    }

    private static RouteGroup group(RouteBoard board) {
        return new RouteGroup(board, Side.RED, START, List.of(KNIGHT));
    }

    private static RouteSearch search(RouteBoard board) {
        return new RouteSearch(group(board), TARGET, Kind.TRAVEL, List.of(TEMPLE));
    }
}
