package com.kniazkov.war.session;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionStatus;
import com.kniazkov.war.ai.composition.CompositionPass;
import com.kniazkov.war.ai.composition.CompositionQuery;
import com.kniazkov.war.ai.composition.StrikeAction;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.command.CommandExecutor;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.StrikeSeriesTest.model;
import static com.kniazkov.war.session.StrikeSeriesTest.refs;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Занятость прохода проверяется заново после каждого условного удара. */
final class CompositionPassageTest {
    @Test
    void eightWinnersBlockTheOnlyApproachButSevenLeaveAPlace() {
        check(7, ActionStatus.AVAILABLE);
        check(8, ActionStatus.IMPOSSIBLE);
    }

    private static void check(int count, ActionStatus expected) {
        var first = new Cell(10, 10);
        var pass = new Cell(11, 10);
        var second = new Cell(10, 11);
        var castle = new Cell(12, 10);
        var map = AssaultFixtures.mountains(castle).terrain(first, Terrain.PLAIN)
                .terrain(pass, Terrain.PLAIN).terrain(second, Terrain.PLAIN);
        var world = AssaultFixtures.world(map, castle);
        var attackers = new ArrayList<UnitId>();
        for (int i = 0; i < count; i++) {
            var next = world.troops().add(TYPES.catapult(), Side.RED, first);
            attackers.add(next.id());
            world = next.state();
        }
        var reserve = world.troops().add(TYPES.spearman(), Side.RED, second);
        var guard = reserve.state().troops().add(TYPES.spearman(), Side.BLUE, pass);
        var game = Orders.start(guard.state());
        var before = model(game);
        var a = new StrikeAction(pass, refs(before, first));
        var b = new StrikeAction(castle, refs(before, second));
        var result = CompositionPass.INSTANCE.analyze(new CompositionQuery(ActionContext.start(before), List.of(a, b)));
        assertEquals(expected, result.status());
        var captured = Orders.apply(game, new FieldCommand.MoveTo(Set.copyOf(attackers), pass));
        assertEquals(count, captured.world().troops().stackAt(pass).orElseThrow().members().size());
        var actual = CommandExecutor.INSTANCE.execute(captured, Side.RED, Orders.to(castle, reserve.id())).state();
        if (count == 8) {
            assertEquals(second, actual.world().troops().location(reserve.id()).orElseThrow());
            assertTrue(result.proposal().isEmpty());
        } else {
            assertTrue(!actual.world().troops().location(reserve.id()).orElseThrow().equals(second));
            assertTrue(result.proposal().isPresent());
        }
    }
}
