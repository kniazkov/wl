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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Прохождение команды от проверки сеансом до исполнения в ядре. */
final class CommandProcessorTest {
    private static final CommandProcessor PROCESSOR = CommandProcessor.INSTANCE;
    private static final UUID SESSION = new UUID(0, 1);
    private static final PositionKey RED = new PositionKey(SESSION, 7, Side.RED);
    private static final PositionKey NEXT = new PositionKey(SESSION, 8, Side.RED);
    private static final Cell FIELD = new Cell(5, 5);
    private final WorldState world = initialWorld();
    private final UnitId id = world.troops().stackAt(FIELD).orElseThrow().members().getFirst();
    private final CancelOrder cancel = new CancelOrder(Set.of(id));
    private final CommandRequest request = new CommandRequest(RED, cancel);

    @Test
    void dispatchesEquivalentKeysForHumanAndComputer() {
        var current = new PositionKey(new UUID(0, 1), 7, Side.RED);
        for (var human : List.of(Side.RED, Side.BLUE)) {
            var game = orders(world, human);
            var execution = PROCESSOR.prepare(game, current, request);
            assertSame(CommandResult.Applied.INSTANCE, execution.result());
            assertTrue(execution.state().world().troops().ordersAt(FIELD).isEmpty());
            assertEquals(1, game.world().troops().ordersAt(FIELD).size());
        }
    }

    @Test
    void lateCancellationKeepsNewRouteForTheSameUnit() {
        var east = new Cell(6, 5);
        var redirected = world.troops().assign(Side.RED, cancel.units(), List.of(east));
        var game = orders(redirected, Side.RED);
        assertRejected(game, NEXT, request, RejectionReason.STALE_POSITION);
        assertEquals(east, game.world().troops().ordersAt(FIELD).getFirst().destination());
    }

    @Test
    void distinguishesReplayFromFreshCancellationOfIdleUnit() {
        var game = PROCESSOR.prepare(orders(world, Side.RED), RED, request).state();
        assertRejected(game, NEXT, request, RejectionReason.STALE_POSITION);
        var repeat = PROCESSOR.prepare(game, NEXT, new CommandRequest(NEXT, cancel));
        assertSame(CommandResult.Unchanged.INSTANCE, repeat.result());
        assertSame(game, repeat.state());
    }

    @Test
    void rejectsRequestFromPreviousSessionAfterReload() {
        var saved = orders(world, Side.RED).snapshot();
        var restored = GameState.restore(world.map(), saved);
        var reloaded = new PositionKey(new UUID(0, 2), RED.revision(), Side.RED);
        assertRejected(restored, reloaded, request, RejectionReason.STALE_POSITION);
    }

    @Test
    void distinguishesAnotherObserverFromAnotherSidesTurn() {
        var game = orders(world, Side.RED);
        var blue = new PositionKey(SESSION, RED.revision(), Side.BLUE);
        var fromBlue = new CommandRequest(blue, cancel);
        assertRejected(game, RED, fromBlue, RejectionReason.STALE_POSITION);
        assertRejected(game, blue, fromBlue, RejectionReason.WRONG_SIDE);
    }

    @Test
    void checksKeyBeforePhaseOrSelection() {
        var payroll = GameState.start(world, Side.RED, 17);
        var future = new CommandRequest(NEXT, cancel);
        assertRejected(payroll, RED, future, RejectionReason.STALE_POSITION);
        assertRejected(payroll, RED, request, RejectionReason.WRONG_PHASE);
        var game = orders(world, Side.RED);
        var missing = new CommandRequest(RED, new CancelOrder(Set.of(new UnitId(999))));
        assertRejected(game, NEXT, missing, RejectionReason.STALE_POSITION);
        assertRejected(game, RED, missing, RejectionReason.INVALID_SELECTION);
    }

    private static void assertRejected(GameState game, PositionKey current, CommandRequest submitted,
                                       RejectionReason reason) {
        var execution = PROCESSOR.prepare(game, current, submitted);
        assertEquals(new CommandResult.Rejected(reason), execution.result());
        assertSame(game, execution.state());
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
