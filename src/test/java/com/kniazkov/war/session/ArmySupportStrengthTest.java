package com.kniazkov.war.session;

import com.kniazkov.war.ai.graph.PositionGraphPass;
import com.kniazkov.war.ai.pass.PassRequest;
import com.kniazkov.war.ai.strength.ArmyPositionPass;
import com.kniazkov.war.ai.strength.ArmyStrengthReport;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P08 оценивает индивидуальные вклады даже при совместной опоре, не приписывая скрытые бонусы. */
final class ArmySupportStrengthTest {
    private static final Cell RED = new Cell(12, 10);
    private static final Cell BLUE = new Cell(2, 10);
    private static final Cell NEUTRAL = new Cell(30, 10);
    private static final Cell BERTH = new Cell(5, 10);

    @Test
    void visibleIdenticalPassengersAndGarrisonEachContributeOnceAndNeutralCastleIsNotAnOpponent() {
        var result = report(coastal(), Side.RED);
        assertEquals(Set.of(Side.RED, Side.BLUE), result.sides().keySet());
        var army = result.sides().get(Side.BLUE).overall();
        assertEquals(TYPES.ship().strength() + 3 * TYPES.spearman().strength(), army.total());
        assertEquals(4, army.contributions().size());
        var passengers = army.contributions().values().stream()
                .filter(value -> value.fighter().fighter() instanceof FighterRef.Visible ref
                        && ref.cell().equals(BERTH) && ref.type() == TYPES.spearman()).toList();
        assertEquals(2, passengers.size());
        passengers.forEach(value -> {
            assertEquals(0, value.time().orElseThrow());
            assertEquals(3.0, value.value());
        });
        assertEquals(1, army.contributions().values().stream()
                .filter(value -> value.fighter().origin().equals(BLUE)).count());
        army.contributions().values().forEach(value -> assertTrue(value.fighter().targets().stream()
                .allMatch(target -> target.castle().equals(RED))));
    }

    @Test
    void ownFlightMakesTheFootmanDangerousButHiddenFlightDoesNotLeakToTheEnemy() {
        var target = new Cell(14, 10);
        var origin = new Cell(10, 10);
        var map = AssaultFixtures.mountains(target).terrain(origin, Terrain.PLAIN);
        var world = AssaultFixtures.world(map, target);
        var knight = world.troops().add(TYPES.knight(), Side.RED, origin);
        var foot = knight.state().troops().add(TYPES.spearman(), Side.RED, origin);
        var game = Orders.start(foot.state().withBonuses(knight.id(), List.of(Bonus.FLIGHT)));
        var exhausted = game.world().withRemainingMovement(knight.id(), 0).withRemainingMovement(foot.id(), 0);
        var tired = game.pickups().afterEvent(Side.RED, exhausted, List.of());
        var own = report(game, Side.RED);
        assertEquals(own, report(tired, Side.RED));
        var footman = own.sides().get(Side.RED).overall().contributions().get(new FighterRef.Own(foot.id()));
        assertEquals(0, footman.time().orElseThrow());
        assertEquals(3.0, footman.value());
        var seen = report(tired, Side.BLUE).sides().get(Side.RED).overall();
        assertEquals(0.0, seen.offensive());
        assertEquals(seen.total(), seen.unreachable());
    }

    private static GameState coastal() {
        var map = new WorldMapBuilder(64);
        for (int x = 0; x < 64; x++) {
            for (int y = 0; y < 64; y++) {
                map.terrain(new Cell(x, y), Terrain.MOUNTAINS);
            }
        }
        for (int x = 5; x < 12; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        map.terrain(new Cell(4, 10), Terrain.PLAIN);
        for (var cell : List.of(RED, BLUE, NEUTRAL)) {
            for (int x = 0; x < 2; x++) {
                for (int y = 0; y < 2; y++) {
                    map.terrain(new Cell(cell.x() + x, cell.y() + y), Terrain.PLAIN);
                }
            }
            map.place(new MapObject(MapObject.Type.CASTLE, cell));
        }
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        var world = new WorldState(map.build(), Map.of(RED, CastleState.starting(spec, Side.RED), BLUE,
                CastleState.starting(spec, Side.BLUE), NEUTRAL, CastleState.neutral(spec, 1)));
        var ship = world.troops().add(TYPES.ship(), Side.BLUE, BERTH);
        var first = ship.state().troops().add(TYPES.spearman(), Side.BLUE, BERTH);
        var second = first.state().troops().add(TYPES.spearman(), Side.BLUE, BERTH);
        var guard = second.state().troops().add(TYPES.spearman(), Side.BLUE, BLUE);
        var neutralGuard = guard.state().troops().add(TYPES.spearman(), Owner.NEUTRAL, NEUTRAL);
        return Orders.start(neutralGuard.state());
    }

    private static ArmyStrengthReport report(GameState game, Side side) {
        var graph = PositionGraphPass.INSTANCE.analyze(new SessionPosition(game).forPlayer(side));
        var before = game.snapshot();
        var result = new PassRequest<>(graph.key(), graph).run(ArmyPositionPass.INSTANCE)
                .valueFor(graph.key()).orElseThrow();
        assertEquals(before, game.snapshot());
        return result;
    }
}
