package com.kniazkov.war.session;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.PositionKey;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Публикация версии и ключей наблюдателей при подтверждении автосохранения. */
final class GameSessionTest {
    private static final Cell FIELD = new Cell(5, 5);
    private final GameState game = orders();
    private final GameSession session = new GameSession(game);
    private final SessionPosition first = session.current();
    private final List<PositionKey> keys = Arrays.stream(Side.values()).map(first::key).toList();
    private final CancelOrder cancel = new CancelOrder(game.world().troops().ordersAt(FIELD).getFirst().members());
    private final CommandRequest request = new CommandRequest(first.key(Side.RED), cancel);

    @Test
    void providesOneStableKeyPerSideIncludingInactiveSides() {
        assertSame(game, first.game());
        assertEquals(0, first.revision());
        assertEquals(8, keys.size());
        for (var side : Side.values()) {
            var key = first.key(side);
            assertEquals(new PositionKey(first.session(), 0, side), key);
            assertSame(key, session.current().key(side));
        }
        assertSame(first, first.next(game));
        assertThrows(NullPointerException.class, () -> first.key(null));
        assertThrows(NullPointerException.class, () -> new SessionPosition(null));
    }

    @Test
    void publishesAllEightKeysOnlyAfterConfirmation() {
        assertTrue(session.prepare(Side.RED, request).isEmpty());
        var snapshot = session.pendingSave().orElseThrow();
        assertSame(first, session.current());
        assertEquals(2, first.game().world().troops().ordersAt(FIELD).size());
        assertEquals(1, snapshot.world().orders().queue(Side.RED).size());
        assertSame(CommandResult.Applied.INSTANCE, session.confirm(snapshot));
        var next = session.current();
        assertNotSame(first, next);
        assertSame(snapshot, next.game().snapshot());
        assertEquals(first.session(), next.session());
        assertEquals(1, next.revision());
        assertTrue(session.pendingSave().isEmpty());
        for (var old : keys) {
            assertSame(old, first.key(old.observer()));
            var current = next.key(old.observer());
            assertNotSame(old, current);
            assertEquals(new PositionKey(old.session(), 1, old.observer()), current);
        }
    }

    @Test
    void staleRequestAndFreshNoOpKeepEveryKeyAndSkipSaving() {
        session.prepare(Side.RED, request);
        session.confirm(session.pendingSave().orElseThrow());
        var current = session.current();
        var before = Arrays.stream(Side.values()).map(current::key).toList();
        assertEquals(new CommandResult.Rejected(RejectionReason.STALE_POSITION),
                session.prepare(Side.RED, request).orElseThrow());
        assertSame(current, session.current());
        assertTrue(session.pendingSave().isEmpty());
        var fresh = new CommandRequest(current.key(Side.RED), cancel);
        assertSame(CommandResult.Unchanged.INSTANCE, session.prepare(Side.RED, fresh).orElseThrow());
        assertSame(current, session.current());
        assertTrue(session.pendingSave().isEmpty());
        before.forEach(key -> assertSame(key, session.current().key(key.observer())));
    }

    @Test
    void retriesSameSnapshotAndIgnoresEarlierConfirmation() {
        session.prepare(Side.RED, request);
        var saved = session.pendingSave().orElseThrow();
        assertThrows(IllegalStateException.class, () -> session.prepare(Side.RED, request));
        assertThrows(IllegalStateException.class, () -> session.confirm(game.snapshot()));
        assertSame(first, session.current());
        assertSame(saved, session.pendingSave().orElseThrow());
        session.confirm(saved);
        assertThrows(IllegalStateException.class, () -> session.confirm(saved));
        var current = session.current();
        var other = new CancelOrder(saved.world().orders().queue(Side.RED).getFirst().members());
        session.prepare(Side.RED, new CommandRequest(current.key(Side.RED), other));
        var pending = session.pendingSave().orElseThrow();
        assertThrows(IllegalStateException.class, () -> session.confirm(saved));
        assertSame(current, session.current());
        assertSame(pending, session.pendingSave().orElseThrow());
        session.confirm(pending);
        assertEquals(2, session.current().revision());
        assertTrue(session.current().game().world().troops().ordersAt(FIELD).isEmpty());
    }

    @Test
    void reloadingTheSameSnapshotStartsAnIndependentSession() {
        var restored = GameState.restore(game.world().map(), game.snapshot());
        var other = new GameSession(restored);
        assertNotEquals(first.session(), other.current().session());
        assertEquals(first.revision(), other.current().revision());
        assertEquals(new CommandResult.Rejected(RejectionReason.STALE_POSITION),
                other.prepare(Side.RED, request).orElseThrow());
        assertSame(restored, other.current().game());
        assertTrue(other.pendingSave().isEmpty());
    }

    @Test
    void changingPhaseAloneAdvancesThePosition() {
        var other = first.next(game.endTurn(Side.RED));
        assertSame(first.game().world(), other.game().world());
        assertEquals(first.session(), other.session());
        assertEquals(first.revision() + 1, other.revision());
        assertNotEquals(first.key(Side.RED), other.key(Side.RED));
    }

    private static GameState orders() {
        var home = new Cell(3, 3);
        var enemy = new Cell(30, 30);
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, home))
                .place(new MapObject(MapObject.Type.CASTLE, enemy))
                .build();
        var units = GameRules.current().units();
        var spec = new CastleSpec(35, List.of(units.spearman()));
        var world = new WorldState(map, Map.of(home, CastleState.starting(spec, Side.RED),
                enemy, CastleState.starting(spec, Side.BLUE)));
        var spearman = world.troops().add(units.spearman(), Side.RED, FIELD);
        var archer = spearman.state().troops().add(units.archer(), Side.RED, FIELD);
        var assigned = archer.state().troops()
                .assign(Side.RED, Set.of(spearman.id()), List.of(new Cell(4, 5)))
                .troops().assign(Side.RED, Set.of(archer.id()), List.of(new Cell(6, 5)));
        return GameState.start(assigned, Side.RED, 17).settle(Side.RED).settle(Side.BLUE)
                .refreshMovement().finishAssessment(Side.BLUE);
    }
}
