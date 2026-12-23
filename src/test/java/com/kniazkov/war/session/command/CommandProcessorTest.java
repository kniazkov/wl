package com.kniazkov.war.session.command;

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
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.PositionKey;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Прохождение команды от проверки сеансом до исполнения в ядре. */
final class CommandProcessorTest {
    private static final CommandProcessor PROCESSOR = CommandProcessor.INSTANCE;
    private static final Cell FIELD = new Cell(5, 5);
    private final WorldState world = initialWorld();
    private final UnitId id = world.troops().stackAt(FIELD).orElseThrow().members().getFirst();
    private final CancelOrder cancel = new CancelOrder(Set.of(id));
    private final SessionPosition start = new SessionPosition(orders(world, Side.RED));
    private final CommandRequest request = new CommandRequest(start.key(Side.RED), cancel);

    @Test
    void dispatchesEquivalentKeysForHumanAndComputer() {
        for (var human : List.of(Side.RED, Side.BLUE)) {
            var current = new SessionPosition(orders(world, human));
            var same = new PositionKey(current.session(), current.revision(), Side.RED);
            var execution = PROCESSOR.prepare(current, Side.RED, new CommandRequest(same, cancel));
            assertSame(CommandResult.Applied.INSTANCE, execution.result());
            assertTrue(execution.state().world().troops().ordersAt(FIELD).isEmpty());
            assertEquals(1, current.game().world().troops().ordersAt(FIELD).size());
        }
    }

    @Test
    void lateCancellationKeepsNewRouteForTheSameUnit() {
        var east = new Cell(6, 5);
        var redirected = world.troops().assign(Side.RED, cancel.units(), List.of(east));
        var current = start.next(orders(redirected, Side.RED));
        assertRejected(current, Side.RED, request, RejectionReason.STALE_POSITION);
        assertEquals(east, current.game().world().troops().ordersAt(FIELD).getFirst().destination());
    }

    @Test
    void distinguishesReplayFromFreshCancellationOfIdleUnit() {
        var next = start.next(PROCESSOR.prepare(start, Side.RED, request).state());
        assertRejected(next, Side.RED, request, RejectionReason.STALE_POSITION);
        var repeat = PROCESSOR.prepare(next, Side.RED, new CommandRequest(next.key(Side.RED), cancel));
        assertSame(CommandResult.Unchanged.INSTANCE, repeat.result());
        assertSame(next.game(), repeat.state());
    }

    @Test
    void rejectsRequestFromPreviousSessionAfterReload() {
        var restored = GameState.restore(world.map(), start.game().snapshot());
        var reloaded = new SessionPosition(restored);
        assertEquals(start.revision(), reloaded.revision());
        assertRejected(reloaded, Side.RED, request, RejectionReason.STALE_POSITION);
    }

    @Test
    void distinguishesAnotherObserverFromAnotherSidesTurn() {
        var fromBlue = new CommandRequest(start.key(Side.BLUE), cancel);
        assertRejected(start, Side.RED, fromBlue, RejectionReason.STALE_POSITION);
        assertRejected(start, Side.BLUE, fromBlue, RejectionReason.WRONG_SIDE);
    }

    @Test
    void checksKeyBeforePhaseOrSelection() {
        var payroll = new SessionPosition(GameState.start(world, Side.RED, 17));
        var future = new CommandRequest(new PositionKey(payroll.session(), 1, Side.RED), cancel);
        assertRejected(payroll, Side.RED, future, RejectionReason.STALE_POSITION);
        var early = new CommandRequest(payroll.key(Side.RED), cancel);
        assertRejected(payroll, Side.RED, early, RejectionReason.WRONG_PHASE);
        var missing = new CancelOrder(Set.of(new UnitId(999)));
        assertRejected(start, Side.RED, new CommandRequest(early.position(), missing), RejectionReason.STALE_POSITION);
        assertRejected(start, Side.RED, new CommandRequest(request.position(), missing),
                RejectionReason.INVALID_SELECTION);
    }

    private static void assertRejected(SessionPosition current, Side sender, CommandRequest submitted,
                                       RejectionReason reason) {
        var execution = PROCESSOR.prepare(current, sender, submitted);
        assertEquals(new CommandResult.Rejected(reason), execution.result());
        assertSame(current.game(), execution.state());
    }

    private static GameState orders(WorldState initial, Side human) {
        return GameState.start(initial, human, 17).settle(Side.RED).settle(Side.BLUE)
                .refreshMovement().finishAssessment(human == Side.RED ? Side.BLUE : Side.RED);
    }

    private static WorldState initialWorld() {
        var home = new Cell(3, 3);
        var enemy = new Cell(30, 30);
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, home))
                .place(new MapObject(MapObject.Type.CASTLE, enemy))
                .build();
        var units = GameRules.current().units();
        var spec = new CastleSpec(35, List.of(units.spearman()));
        var initial = new WorldState(map, Map.of(home, CastleState.starting(spec, Side.RED),
                enemy, CastleState.starting(spec, Side.BLUE)));
        var spearman = initial.troops().add(units.spearman(), Side.RED, FIELD);
        return spearman.state().troops().assign(Side.RED, Set.of(spearman.id()), List.of(new Cell(4, 5)));
    }
}
