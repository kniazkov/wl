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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет аренду, очистку, точные свидетели и границу владения рабочими массивами. */
final class UniformWorkspaceTest {
    private static final Cell START = new Cell(4, 10);
    private static final Cell GOAL = new Cell(17, 10);
    private static final Cell TEMPLE = new Cell(9, 9);
    private static final Cell GATE = new Cell(5, 10);
    private static final Unit KNIGHT = new Unit(new UnitId(1), UnitCatalog.V1.knight(), Side.RED);

    @Test
    void exclusiveConcurrentLeasesHaveBoundedCapacityAndResetEverySlot() throws Exception {
        var map = map(256);
        try (var pool = new UniformWorkspacePool(map, 2);
             var workers = Executors.newFixedThreadPool(2)) {
            var entered = new CountDownLatch(2);
            var release = new CountDownLatch(1);
            var first = workers.submit(() -> borrow(pool, map, entered, release));
            var second = workers.submit(() -> borrow(pool, map, entered, release));
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                assertEquals(2, pool.retained());
                assertNull(pool.acquire(map));
                assertNull(pool.acquire(map(256)));
            } finally {
                release.countDown();
            }
            var one = first.get(5, TimeUnit.SECONDS);
            var two = second.get(5, TimeUnit.SECONDS);
            assertNotSame(one, two);
            var reused = pool.acquire(map);
            assertTrue(reused == one || reused == two);
            assertClean(reused, 256);
            pool.release(reused);
            assertEquals(2, pool.retained());
            pool.close();
            assertEquals(0, pool.retained());
        }
    }

    private static UniformWorkspace borrow(UniformWorkspacePool pool, WorldMap map, CountDownLatch entered,
                                           CountDownLatch release) throws InterruptedException {
        var workspace = pool.acquire(map);
        var root = new UniformRouteSearch.Node(0, null, 0, 0, 0, 0);
        int last = workspace.best().length - 1;
        workspace.best()[last] = new UniformRouteSearch.Node(last, root, 2, 1, 1, 1);
        workspace.costs()[last] = -2;
        workspace.benefits()[last] = 3;
        workspace.overlaps()[last] = 2;
        entered.countDown();
        try {
            assertTrue(release.await(5, TimeUnit.SECONDS));
            assertEquals(root, workspace.best()[last].parent());
        } finally {
            pool.release(workspace);
        }
        return workspace;
    }

    @Test
    void repeatedRequestsChangingOccupancyPaceBenefitAndOverlapKeepOldWitness() {
        for (int size : List.of(64, 128, 256)) {
            var map = map(size);
            try (var pool = new UniformWorkspacePool(map, 1)) {
                var before = compare(map, pool, Set.of(), KNIGHT, List.of(TEMPLE));
                assertFalse(before.isEmpty());
                compare(map, pool, Set.of(GATE), KNIGHT.withRemainingMovement(0), List.of(GATE));
                compare(map, pool, Set.of(), KNIGHT.withTempleVisited(TEMPLE), List.of());
                assertEquals(before, compare(map, pool, Set.of(), KNIGHT, List.of(TEMPLE)));
                var held = pool.acquire(map);
                assertClean(held, size);
                // При занятом пуле полный путь всё равно вычисляется без ожидания аренды.
                assertEquals(before, compare(map, pool, Set.of(), KNIGHT, List.of(TEMPLE)));
                assertClean(held, size);
                pool.release(held);
                assertEquals(1, pool.retained());
            }
        }
    }

    @Test
    void cancellationAndFailureDuringRealSearchReturnCleanWorkspace() {
        var map = map(64);
        try (var pool = new UniformWorkspacePool(map, 1)) {
            var first = pool.acquire(map);
            pool.release(first);
            var cancelled = new WorkspaceTestBoard(map, pool, Set.of(), () -> Thread.currentThread().interrupt());
            try {
                assertThrows(CancellationException.class, () -> search(cancelled, KNIGHT, List.of()).find());
            } finally {
                Thread.interrupted();
            }
            assertReturned(pool, map, first);
            var failed = new WorkspaceTestBoard(map, pool, Set.of(), () -> {
                throw new IllegalStateException("Проверка ошибки прохода");
            });
            assertThrows(IllegalStateException.class, () -> search(failed, KNIGHT, List.of()).find());
            assertReturned(pool, map, first);
            pool.close();
            assertEquals(0, pool.retained());
        }
    }

    @Test
    void unprovenAttemptAndLateReleaseCannotLeaveOldFactsOrResurrectPool() {
        var map = map(64);
        try (var pool = new UniformWorkspacePool(map, 1);
             var independent = new UniformWorkspacePool(map, 1)) {
            var first = pool.acquire(map);
            var separate = independent.acquire(map);
            assertNotSame(first, separate);
            independent.release(separate);
            var board = new WorkspaceTestBoard(map, pool, Set.of(), () -> { });
            var group = new RouteGroup(board, Side.RED, START, List.of(KNIGHT));
            var rules = new RouteCells(group, GOAL, false);
            var unavailable = new TravelParty.UniformPace(MovementProfile.LAND, 1, 0);
            try {
                assertTrue(new UniformRouteSearch(rules, Kind.TRAVEL, Set.of(), unavailable, first)
                        .find().isEmpty());
            } finally {
                pool.release(first);
            }
            assertReturned(pool, map, first);
            var held = pool.acquire(map);
            pool.close();
            pool.release(held);
            assertEquals(0, pool.retained());
            assertNull(pool.acquire(map));
        }
    }

    private static void assertReturned(UniformWorkspacePool pool, WorldMap map, UniformWorkspace expected) {
        var reused = pool.acquire(map);
        assertSame(expected, reused);
        assertClean(reused, map.size());
        pool.release(reused);
    }

    private static void assertClean(UniformWorkspace workspace, int size) {
        assertEquals(size * size, workspace.best().length);
        for (int index = 0; index < size * size; index++) {
            assertNull(workspace.best()[index]);
            assertEquals(0, workspace.costs()[index]);
            assertEquals(0, workspace.benefits()[index]);
            assertEquals(0, workspace.overlaps()[index]);
        }
    }

    private static List<Cell> compare(WorldMap map, UniformWorkspacePool pool, Set<Cell> blocked,
                                      Unit knight, List<Cell> previous) {
        var ordinary = new WorkspaceTestBoard(map, null, blocked, () -> { });
        var reused = new WorkspaceTestBoard(map, pool, blocked, () -> { });
        var old = search(ordinary, knight, previous);
        var actual = search(reused, knight, previous).find();
        assertEquals(old.find(), actual);
        assertEquals(search(ordinary, knight, previous).findGeneral(), actual);
        return actual;
    }

    private static RouteSearch search(RouteBoard board, Unit knight, List<Cell> previous) {
        return new RouteSearch(new RouteGroup(board, Side.RED, START, List.of(knight)), GOAL, Kind.TRAVEL, previous);
    }

    private static WorldMap map(int size) {
        return new WorldMapBuilder(size).terrain(GATE, Terrain.FOREST)
                .place(new MapObject(MapObject.Type.TEMPLE, TEMPLE)).build();
    }

}
