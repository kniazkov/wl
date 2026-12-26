package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.GameSession;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет открытые сроки по всем восьми моделям без переноса личных сведений. */
final class ForeignTimingCacheTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell EMPTY = new Cell(52, 4);
    private static final Cell RUINS = new Cell(30, 10);
    private static final Cell TEMPLE = new Cell(29, 10);
    private static final Cell RED = new Cell(2, 4);
    private static final Cell FIELD = new Cell(5, 8);

    @Test
    void allObserversHaveExactInputsScoresAndBoundedReuse() {
        for (int size : List.of(64, 128)) {
            var session = position(world(size));
            var cache = new ForeignTimingCache();
            var assessor = new CachedStrengthAssessment();
            for (var side : Side.values()) {
                var position = session.forPlayer(side);
                var graph = new PositionGraph(position);
                assertEquals(ArmyStrengthInput.from(graph), cache.capture(graph));
                assertEquals(SideStrengthPass.INSTANCE.analyze(graph), assessor.assess(position).orElseThrow());
            }
            assertEquals(8, cache.size());
            assertEquals(8, cache.misses());
            assertEquals(48, cache.hits());
            assertEquals(ArmyStrengthInput.from(graph(session, Side.RED)), cache.capture(graph(session, Side.RED)));
            assertEquals(55, cache.hits());
            assessor.clear();
            assertEquals(0, assessor.size());
        }
    }

    @Test
    void publicChangesInvalidateAllEntriesIncludingEmptyCastleAndGuard() {
        var base = world(64);
        var cache = new ForeignTimingCache();
        var session = position(base);
        verify(cache, session, Side.RED);
        invalidates(cache, session, base.withCastleOwner(EMPTY, Side.BLUE));
        invalidates(cache, session, base.withRuinsTaken(RUINS));
        invalidates(cache, session, base.bags().drop(Side.RED, new UnitId(1), Set.of(0)));
        invalidates(cache, session, base.troops().add(TYPES.archer(), Side.RED, FIELD).state());
        invalidates(cache, session, base.troops().add(TYPES.archer(), Side.BLUE, new Cell(50, 8)).state());
        invalidates(cache, session, base.troops().add(TYPES.archer(), Side.CYAN, new Cell(50, 8)).state());
        var replaced = base.troops().removeCasualty(new UnitId(2), RED)
                .troops().add(TYPES.archer(), Side.RED, RED).state();
        invalidates(cache, session, replaced);
        var moved = base.troops().assign(Side.RED, Set.of(new UnitId(2)), List.of(new Cell(2, 6)))
                .troops().recordStep(Side.RED, new UnitId(2));
        invalidates(cache, session, moved);
        invalidates(cache, session, world(64));
    }

    @Test
    void privateChangesRecalculateOwnerButKeepAllForeignModels() {
        var base = world(64);
        var session = position(base);
        var cache = new ForeignTimingCache();
        var original = verify(cache, session, Side.RED);
        var changed = base.withTempleVisited(new UnitId(1), TEMPLE)
                .withBonuses(new UnitId(1), List.of(Bonus.FLIGHT, Bonus.MOVEMENT))
                .withRemainingMovement(new UnitId(1), 0);
        var next = session.next(position(changed).game());
        var actual = verify(cache, next, Side.RED);
        assertEquals(7, cache.misses());
        assertEquals(7, cache.hits());
        assertNotEquals(original, actual);
        assertEquals(foreign(original, Side.RED), foreign(actual, Side.RED));
    }

    @Test
    void sameMapNewSessionAndExplicitClearDiscardOldEntries() {
        var base = world(64);
        var cache = new ForeignTimingCache();
        verify(cache, position(base), Side.BLUE);
        verify(cache, position(base), Side.RED);
        assertEquals(14, cache.misses());
        cache.clear();
        assertEquals(0, cache.size());
        verify(cache, position(base), Side.RED);
        assertEquals(21, cache.misses());
    }

    @Test
    void sevenComputerHistoriesMatchUncachedSessionBeforeFirstOrders() {
        var game = position(world(64)).game();
        var cached = new GameSession(game, new CachedStrengthAssessment());
        var simple = new GameSession(game, position ->
                Optional.of(SideStrengthPass.INSTANCE.analyze(new PositionGraph(position))));
        advance(cached);
        advance(simple);
        assertEquals(simple.current().game().snapshot(), cached.current().game().snapshot());
        for (var side : Side.values()) {
            assertEquals(simple.current().forPlayer(side).strengthHistory(),
                    cached.current().forPlayer(side).strengthHistory());
            assertEquals(side == Side.RED ? 0 : 1, cached.current().forPlayer(side).strengthHistory().size());
        }
    }

    private static void advance(GameSession session) {
        while (session.current().game().turn().phase() != TurnPhase.ORDERS) {
            assertTrue(session.advance(session.current()).isEmpty());
            session.confirm(session.pendingSave().orElseThrow());
        }
    }

    @Test
    void cancelledAssessmentClearsEvenPreviouslyCompletedEntries() {
        var session = position(world(64));
        var assessor = new CachedStrengthAssessment();
        assessor.assess(session.forPlayer(Side.BLUE));
        assertEquals(7, assessor.size());
        try {
            Thread.currentThread().interrupt();
            assertThrows(CancellationException.class, () -> assessor.assess(session.forPlayer(Side.RED)));
        } finally {
            Thread.interrupted();
        }
        assertEquals(0, assessor.size());
        assertEquals(SideStrengthPass.INSTANCE.analyze(graph(session, Side.RED)),
                assessor.assess(session.forPlayer(Side.RED)).orElseThrow());
    }

    private static void invalidates(ForeignTimingCache cache, SessionPosition original, WorldState change) {
        verify(cache, original, Side.RED);
        long before = cache.misses();
        verify(cache, original.next(position(change).game()), Side.RED);
        assertEquals(before + 7, cache.misses());
        assertEquals(7, cache.size());
    }

    private static List<FighterTiming> foreign(ArmyStrengthInput input, Side observer) {
        var result = input.fighters().stream().filter(fighter -> fighter.owner() != observer).toList();
        assertTrue(result.stream().allMatch(fighter -> fighter.fighter() instanceof FighterRef.Visible));
        return result;
    }

    private static ArmyStrengthInput verify(ForeignTimingCache cache, SessionPosition session, Side side) {
        var graph = graph(session, side);
        var actual = cache.capture(graph);
        assertEquals(ArmyStrengthInput.from(graph), actual);
        return actual;
    }

    private static PositionGraph graph(SessionPosition session, Side side) {
        return new PositionGraph(session.forPlayer(side));
    }

    private static SessionPosition position(WorldState world) {
        return new SessionPosition(GameState.start(world, Side.RED, 19));
    }

    private static WorldState world(int size) {
        var map = new WorldMapBuilder(size);
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                map.terrain(new Cell(x, y), y >= 3 && y <= 11 && x <= 55
                        ? Terrain.PLAIN : Terrain.MOUNTAINS);
            }
        }
        var towns = new HashMap<Cell, CastleState>();
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        for (var side : Side.values()) {
            var cell = new Cell(RED.x() + side.ordinal() * 6, RED.y());
            map.place(new MapObject(MapObject.Type.CASTLE, cell));
            towns.put(cell, CastleState.starting(spec, side));
        }
        map.place(new MapObject(MapObject.Type.CASTLE, EMPTY));
        towns.put(EMPTY, CastleState.starting(spec, Side.RED));
        map.place(new MapObject(MapObject.Type.RUINS, RUINS));
        map.place(new MapObject(MapObject.Type.TEMPLE, TEMPLE));
        var world = new WorldState(map.build(), towns, Map.of(RUINS, new RuinsSpec(TYPES.wizard(),
                new GoldReward(1200))));
        var knight = world.troops().add(TYPES.knight(), Side.RED, FIELD);
        var updated = knight.state().withBonuses(knight.id(), List.of(Bonus.COMMAND_1));
        for (var side : Side.values()) {
            updated = updated.troops().add(TYPES.spearman(), side,
                    new Cell(RED.x() + side.ordinal() * 6, RED.y())).state();
        }
        return updated;
    }
}
