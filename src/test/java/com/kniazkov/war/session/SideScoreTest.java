package com.kniazkov.war.session;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.strength.SideStrengthPass;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.strength.SideScore;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P12: формула из ТЗ, география, казна и границы наблюдения. */
final class SideScoreTest {
    private static final Cell FIELD = new Cell(27, 28);

    @Test
    void exampleP12TwoUsesTheBestProductAndCountsOnlyKnownBonuses() {
        var game = force(false, Bonus.COMMAND_2);
        assertEquals(new SideScore(30, 10, 4), score(game, Side.RED, Side.RED));
        assertEquals(44, score(game, Side.RED, Side.RED).total());
        assertEquals(new SideScore(30, 10, 2), score(game, Side.BLUE, Side.RED));
        assertEquals(42, score(game, Side.BLUE, Side.RED).total());
        assertEquals(score(game, Side.BLUE, Side.RED), score(force(false, Bonus.COMMAND_4), Side.BLUE, Side.RED));
    }

    @Test
    void exampleP12OneIsIndependentOfEnumerationAndDoesNotCountKnightTwice() {
        var first = force(false, Bonus.COMMAND_2);
        var second = force(true, Bonus.COMMAND_2);
        assertEquals(score(first, Side.RED, Side.RED), score(second, Side.RED, Side.RED));
        assertEquals(score(first, Side.BLUE, Side.RED), score(second, Side.BLUE, Side.RED));
        var before = first.snapshot();
        assertEquals(score(first, Side.RED, Side.RED), score(first, Side.RED, Side.RED));
        assertEquals(before, first.snapshot());
    }

    @Test
    void treasuryAloneDoesNotIncreaseStrengthButRoutesDo() {
        var slow = road(false, 100);
        var rich = road(false, 5000);
        var fast = road(true, 100);
        var before = score(slow, Side.RED, Side.RED);
        var after = score(fast, Side.RED, Side.RED);
        assertEquals(before, score(rich, Side.RED, Side.RED));
        assertEquals(before.castles(), after.castles());
        assertTrue(after.army() > before.army());
    }

    private static GameState force(boolean reverse, Bonus bonus) {
        var spec = new CastleSpec(35, List.of(TYPES.spearman(), TYPES.griffin()));
        var towns = Map.of(Orders.HOME, CastleState.starting(spec, Side.RED),
                Orders.ENEMY, CastleState.starting(spec, Side.BLUE));
        var world = new WorldState(Orders.map().build(), towns);
        // Захват разрушает стену; повторный захват оставляет нулевой уровень.
        world = world.withCastleOwner(Orders.HOME, Side.BLUE).withCastleOwner(Orders.HOME, Side.RED);
        for (int index = 0; index < 5; index++) {
            boolean knight = reverse ? index == 0 : index == 4;
            var addition = world.troops().add(knight ? TYPES.knight() : TYPES.cavalry(), Side.RED, FIELD);
            world = knight ? addition.state().withBonuses(addition.id(), List.of(bonus)) : addition.state();
        }
        return Orders.start(world);
    }

    private static GameState road(boolean road, int gold) {
        var map = Orders.map();
        if (road) {
            for (int index = 5; index < 28; index++) {
                map.road(new Cell(index, index));
            }
        }
        var world = new WorldState(map.build(), Orders.castles());
        var addition = world.troops().add(TYPES.spearman(), Side.RED, new Cell(5, 5));
        return GameState.start(addition.state().economy().credit(Side.RED, gold), Side.RED, 17);
    }

    private static SideScore score(GameState game, Side observer, Side subject) {
        var graph = new PositionGraph(new SessionPosition(game).forPlayer(observer));
        return SideStrengthPass.INSTANCE.analyze(graph).sides().get(subject);
    }
}
