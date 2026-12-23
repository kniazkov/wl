package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Результат отмены заданий в настоящем раунде для человека и ИИ. */
final class OrderCancellationTest {
    private static final OrderCancellation CANCEL = OrderCancellation.INSTANCE;
    private static final Cell FIELD = new Cell(5, 5);
    private final WorldState initial = initialWorld();
    private final List<UnitId> group = initial.troops().stackAt(FIELD).orElseThrow().members();
    private final CancelOrder one = new CancelOrder(Set.of(group.getFirst()));

    @Test
    void changesOnlySelectedOrdersForHumanAndComputer() {
        for (Side human : List.of(Side.RED, Side.BLUE)) {
            var before = orders(human);
            var oldQueue = before.world().troops().ordersAt(FIELD);
            var execution = CANCEL.execute(before, Side.RED, one);
            var after = execution.state();
            assertSame(CommandResult.Applied.INSTANCE, execution.result());
            assertNotSame(before, after);
            assertEquals(before.turn(), after.turn());
            assertSame(before.snapshot().random(), after.snapshot().random());
            assertSame(before.world().snapshot().units(), after.world().snapshot().units());
            assertSame(before.world().snapshot().deployment(), after.world().snapshot().deployment());
            assertEquals(2, oldQueue.size());
            assertEquals(List.of(oldQueue.getLast()), after.world().troops().ordersAt(FIELD));
            assertEquals(oldQueue, before.world().troops().ordersAt(FIELD));
            var restored = GameState.restore(initial.map(), after.snapshot());
            assertEquals(List.of(oldQueue.getLast()), restored.world().troops().ordersAt(FIELD));
        }
    }

    @Test
    void cancellingAgainKeepsTheSameGameAndSnapshot() {
        var game = CANCEL.execute(orders(Side.RED), Side.RED, one).state();
        var repeat = CANCEL.execute(game, Side.RED, one);
        assertSame(CommandResult.Unchanged.INSTANCE, repeat.result());
        assertSame(game, repeat.state());
        assertSame(game.snapshot(), repeat.state().snapshot());
    }

    @Test
    void selectionCanIncludeIdleUnits() {
        var game = CANCEL.execute(orders(Side.RED), Side.RED, one).state();
        var all = new CancelOrder(Set.copyOf(group));
        var execution = CANCEL.execute(game, Side.RED, all);
        assertSame(CommandResult.Applied.INSTANCE, execution.result());
        assertTrue(execution.state().world().troops().ordersAt(FIELD).isEmpty());
        assertSame(CommandResult.Unchanged.INSTANCE, CANCEL.execute(execution.state(), Side.RED, all).result());
    }

    @Test
    void rejectsTheWholeSelectionWithoutRevealingWhichUnitFailed() {
        var game = orders(Side.RED);
        var troops = game.world().troops();
        var otherStack = troops.stackAt(new Cell(3, 3)).orElseThrow().members().getFirst();
        var enemy = troops.stackAt(new Cell(30, 30)).orElseThrow().members().getFirst();
        for (var invalid : List.of(otherStack, enemy, new UnitId(999))) {
            var selected = Set.of(group.getFirst(), invalid);
            var result = CANCEL.execute(game, Side.RED, new CancelOrder(selected));
            assertRejected(game, result, RejectionReason.INVALID_SELECTION);
            assertThrows(IllegalArgumentException.class, () -> troops.cancel(Side.RED, selected));
        }
        assertEquals(2, troops.ordersAt(FIELD).size());
    }

    @Test
    void checksPhaseAndSideBeforeSelection() {
        var payroll = GameState.start(initial, Side.RED, 17);
        assertRejected(payroll, CANCEL.execute(payroll, Side.RED, one), RejectionReason.WRONG_PHASE);
        var game = orders(Side.RED);
        assertRejected(game, CANCEL.execute(game, Side.BLUE, one), RejectionReason.WRONG_SIDE);
    }

    private static void assertRejected(GameState game, CommandExecution execution, RejectionReason reason) {
        assertEquals(new CommandResult.Rejected(reason), execution.result());
        assertSame(game, execution.state());
        assertSame(game.snapshot(), execution.state().snapshot());
    }

    private GameState orders(Side human) {
        var world = initial.troops().assign(Side.RED, one.units(), List.of(new Cell(4, 5)))
                .troops().assign(Side.RED, Set.of(group.getLast()), List.of(new Cell(6, 5)));
        return GameState.start(world, human, 17).settle(Side.RED).settle(Side.BLUE)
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
        var world = new WorldState(map, Map.of(home, CastleState.starting(spec, Side.RED),
                enemy, CastleState.starting(spec, Side.BLUE)));
        return world.troops().add(units.spearman(), Side.RED, FIELD).state()
                .troops().add(units.archer(), Side.RED, FIELD).state()
                .troops().add(units.spearman(), Side.RED, home).state()
                .troops().add(units.spearman(), Side.BLUE, enemy).state();
    }
}
