package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.ai.strength.ArmyPerspective;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет точность индекса публичных фактов, в том числе для чужой моделируемой стороны. */
final class FleetObstaclesTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell NEUTRAL = new Cell(55, 8);
    private static final Cell LIBRARY = new Cell(5, 5);
    private static final Cell GUARD = new Cell(20, 2);
    private static final Cell TAKEN = new Cell(2, 20);
    private static final Cell MOVE_TO = new Cell(5, 13);

    @Test
    void everyRawCellAndSideMatchesPublicInspectionIncludingAliasesAndNull() {
        var world = world(256);
        Inspection red = new PositionInspection(world, Side.RED);
        Inspection blue = new ArmyPerspective(red, Side.BLUE);
        assertInstanceOf(RuinsInspectionView.Known.class, red.ruins(GUARD).orElseThrow());
        assertSame(RuinsInspectionView.UNKNOWN, blue.ruins(GUARD).orElseThrow());
        assertSame(RuinsInspectionView.TAKEN, blue.ruins(TAKEN).orElseThrow());
        assertSame(Owner.NEUTRAL, red.ownerAt(NEUTRAL.step(Direction.SOUTH_EAST)).orElseThrow());
        compareAll(red);
        compareAll(blue);
    }

    private static void compareAll(Inspection view) {
        var board = new FleetBoard(view, 2);
        try {
            assertEquals(65_536, board.obstacleIndex().orElseThrow().retainedBytes());
            var geometry = view.map().indexedGeometry().orElseThrow();
            for (int index = 0; index < geometry.count(); index++) {
                var cell = geometry.cell(index);
                var owner = view.ownerAt(cell).orElse(null);
                for (var side : Side.values()) {
                    assertEquals(owner != null && owner != side, board.hostile(cell, side));
                }
                assertEquals(owner != null, board.hostile(cell, null));
                assertEquals(view.ruins(cell).filter(ruins -> ruins != RuinsInspectionView.TAKEN).isPresent(),
                        board.guarded(cell));
            }
            var raw = new FleetBoard(view);
            for (var cell : List.of(new Cell(-1, 0), new Cell(256, 0), new Cell(0, 256),
                    new Cell(Integer.MAX_VALUE, Integer.MIN_VALUE))) {
                compareInvalid(raw, board, cell);
            }
            compareInvalid(raw, board, null);
        } finally {
            board.discardMemo();
        }
    }

    private static void compareInvalid(FleetBoard raw, FleetBoard indexed, Cell cell) {
        var oldHostile = assertThrows(RuntimeException.class, () -> raw.hostile(cell, null));
        var newHostile = assertThrows(RuntimeException.class, () -> indexed.hostile(cell, null));
        assertEquals(oldHostile.getClass(), newHostile.getClass());
        var oldGuarded = assertThrows(RuntimeException.class, () -> raw.guarded(cell));
        var newGuarded = assertThrows(RuntimeException.class, () -> indexed.guarded(cell));
        assertEquals(oldGuarded.getClass(), newGuarded.getClass());
    }

    @Test
    void copiesShareOnlyPublicSnapshotAndNewPositionHasIndependentFacts() {
        var world = world(256);
        var view = new PositionInspection(world, Side.RED);
        var root = new FleetBoard(view, 2);
        var copy = root.copy();
        var raw = new FleetBoard(view);
        var index = root.obstacleIndex().orElseThrow();
        assertSame(index, copy.obstacleIndex().orElseThrow());
        var before = field(Side.RED);
        var unit = view.ownStack(before).orElseThrow().units().getFirst();
        for (var board : List.of(copy, raw)) {
            board.move(before, MOVE_TO, Set.of(unit.id()), Map.of(unit.id(), 0));
            board.refresh();
        }
        assertTrue(root.units(MOVE_TO).isEmpty());
        assertEquals(raw.units(MOVE_TO), copy.units(MOVE_TO));
        assertEquals(1, copy.occupied(MOVE_TO));
        assertEquals(0, copy.occupied(before));
        assertEquals(raw.hostile(before, Side.BLUE), copy.hostile(before, Side.BLUE));
        assertEquals(raw.hostile(MOVE_TO, Side.BLUE), copy.hostile(MOVE_TO, Side.BLUE));
        var changed = world.withCastleOwner(NEUTRAL, Side.RED).withRuinsTaken(GUARD);
        var next = new FleetBoard(new PositionInspection(changed, Side.RED), 1);
        assertNotSame(index, next.obstacleIndex().orElseThrow());
        assertFalse(next.hostile(NEUTRAL, Side.RED));
        assertFalse(next.guarded(GUARD));
        assertTrue(root.hostile(NEUTRAL, Side.RED));
        assertTrue(root.guarded(GUARD));
        root.discardMemo();
        assertEquals(0, index.retainedBytes());
        assertTrue(copy.hostile(NEUTRAL, Side.RED));
        assertTrue(copy.guarded(GUARD));
        assertEquals(65_536, next.obstacleIndex().orElseThrow().retainedBytes());
        next.discardMemo();
    }

    @Test
    void smallerUnreusedAndNoncanonicalBoardsKeepOriginalPath() {
        for (int size : List.of(64, 128, 256)) {
            var view = new PositionInspection(world(size), Side.RED);
            var raw = new FleetBoard(view);
            assertTrue(raw.obstacleIndex().isEmpty());
            var board = new FleetBoard(view, 1);
            assertEquals(size == 256, board.obstacleIndex().isPresent());
            board.discardMemo();
        }
        var view = new PositionInspection(world(256), Side.RED);
        var map = (WorldMap) Proxy.newProxyInstance(WorldMap.class.getClassLoader(), new Class<?>[]{WorldMap.class},
                (proxy, method, args) -> method.getName().equals("indexedGeometry")
                        ? Optional.empty() : invoke(view.map(), method, args));
        var noncanonical = (Inspection) Proxy.newProxyInstance(Inspection.class.getClassLoader(),
                new Class<?>[]{Inspection.class},
                (proxy, method, args) -> method.getName().equals("map") ? map : invoke(view, method, args));
        var board = new FleetBoard(noncanonical, 2);
        assertTrue(board.obstacleIndex().isEmpty());
        assertTrue(board.hostile(NEUTRAL, Side.RED));
        assertTrue(board.guarded(GUARD));
        board.discardMemo();
    }

    @Test
    void scanReadsOnlyExactPublicQueriesAndCancelsWithoutPublishing() {
        var view = new PositionInspection(world(256), Side.RED);
        var seen = new AtomicInteger();
        var counted = publicOnly(view, seen, () -> { });
        var index = new FleetObstacles(counted, view.map().indexedGeometry().orElseThrow());
        assertEquals(65_536, seen.get());
        index.discard();
        var interrupted = publicOnly(view, new AtomicInteger(), () -> Thread.currentThread().interrupt());
        try {
            assertThrows(CancellationException.class,
                    () -> new FleetObstacles(interrupted, view.map().indexedGeometry().orElseThrow()));
        } finally {
            Thread.interrupted();
        }
        var failure = new IllegalStateException("Проверка сбоя при скане");
        var failed = publicOnly(view, new AtomicInteger(), () -> {
            throw failure;
        });
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> new FleetObstacles(failed, view.map().indexedGeometry().orElseThrow())));
        var retry = new FleetObstacles(counted, view.map().indexedGeometry().orElseThrow());
        assertEquals(65_536, retry.retainedBytes());
        retry.discard();
    }

    private static Inspection publicOnly(Inspection view, AtomicInteger seen, Runnable onSearch) {
        return (Inspection) Proxy.newProxyInstance(Inspection.class.getClassLoader(), new Class<?>[]{Inspection.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("ownerAt") && seen.incrementAndGet() == 300) {
                        onSearch.run();
                    }
                    return switch (method.getName()) {
                        case "map", "ownerAt", "ruins" -> invoke(view, method, args);
                        default -> throw new AssertionError("Лишний запрос " + method.getName());
                    };
                });
    }

    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException failure) {
            throw failure.getCause();
        }
    }

    private static WorldState world(int size) {
        var builder = new WorldMapBuilder(size);
        var castles = new HashMap<Cell, CastleState>();
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        for (var side : Side.values()) {
            var cell = new Cell(3 + side.ordinal() * 4, 8);
            builder.place(new MapObject(MapObject.Type.CASTLE, cell));
            castles.put(cell, CastleState.starting(spec, side));
        }
        builder.place(new MapObject(MapObject.Type.CASTLE, NEUTRAL));
        castles.put(NEUTRAL, CastleState.neutral(spec, 2));
        builder.place(new MapObject(MapObject.Type.LIBRARY, LIBRARY))
                .place(new MapObject(MapObject.Type.RUINS, GUARD))
                .place(new MapObject(MapObject.Type.RUINS, TAKEN));
        var den = new RuinsSpec(TYPES.wizard(), new GoldReward(1200));
        var world = new WorldState(builder.build(), castles, Map.of(GUARD, den, TAKEN, den))
                .withRuinsTaken(TAKEN).troops().add(TYPES.knight(), Side.RED, LIBRARY).state();
        for (var side : Side.values()) {
            world = world.troops().add(TYPES.spearman(), side, field(side)).state();
        }
        return world;
    }

    private static Cell field(Side side) {
        return new Cell(4 + side.ordinal() * 4, 13);
    }
}
