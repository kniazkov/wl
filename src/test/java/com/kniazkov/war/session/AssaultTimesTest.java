package com.kniazkov.war.session;

import com.kniazkov.war.ai.ferry.AssaultPass;
import com.kniazkov.war.ai.ferry.AssaultQuery;
import com.kniazkov.war.ai.ferry.AssaultQuery.Moment;
import com.kniazkov.war.ai.ferry.AssaultTimesQuery;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Независимые вражеские цели не становятся промежуточными клетками пути. */
final class AssaultTimesTest {
    private static final Cell FIRST = new Cell(12, 10);
    private static final Cell SECOND = new Cell(20, 10);
    private static final Cell START = new Cell(5, 10);

    @Test
    void hostileTerminalBlocksOtherCastleAndItsAliasHasTheSameDuration() {
        var map = mountains();
        for (int x = START.x(); x < SECOND.x(); x++) {
            map.terrain(new Cell(x, START.y()), Terrain.PLAIN);
        }
        var foot = world(map).troops().add(TYPES.spearman(), Side.RED, START);
        var ready = Orders.start(foot.state());
        var alias = new Cell(13, 11);
        var targets = List.of(FIRST, SECOND, alias, Orders.HOME, new Cell(-1, 0));
        var selected = Set.of(foot.id());
        var result = compare(ready, selected, targets, Moment.FULL_TURN, Set.of());
        assertTrue(result.get(FIRST).isPresent());
        assertEquals(result.get(FIRST), result.get(alias));
        assertTrue(result.get(SECOND).isEmpty());
        assertTrue(result.get(Orders.HOME).isEmpty());
        assertTrue(result.get(new Cell(-1, 0)).isEmpty());
    }

    @Test
    void mixedMovementAndIndividualPointsGiveExactlyTheOriginalDeadlines() {
        var map = mountains();
        for (int x = START.x(); x <= SECOND.x() + 2; x++) {
            for (int y : List.of(9, 10, 11, 12)) {
                map.terrain(new Cell(x, y), x % 3 == 0 ? Terrain.FOREST : Terrain.PLAIN);
            }
        }
        var foot = world(map).troops().add(TYPES.spearman(), Side.RED, START);
        var archer = foot.state().troops().add(TYPES.archer(), Side.RED, START);
        var knight = archer.state().troops().add(TYPES.knight(), Side.RED, START);
        var game = Orders.start(knight.state().withBonuses(knight.id(), List.of(Bonus.MOVEMENT)));
        var tired = game.world().withRemainingMovement(foot.id(), 2).withRemainingMovement(archer.id(), 1);
        var ready = game.pickups().afterEvent(Side.RED, tired, List.of());
        var selection = Set.of(foot.id(), archer.id(), knight.id());
        for (var moment : Moment.values()) {
            var result = compare(ready, selection, List.of(FIRST, SECOND), moment, Set.of());
            assertTrue(result.values().stream().allMatch(OptionalInt::isPresent));
        }
    }

    @Test
    void shipAndKnightAlternativesRemainAvailableAndReservationsRemainInForce() {
        var map = mountains();
        var origin = new Cell(4, 10);
        map.terrain(origin, Terrain.PLAIN);
        for (int x = START.x(); x < SECOND.x(); x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var ship = world(map).troops().add(TYPES.ship(), Side.RED, START);
        var foot = ship.state().troops().add(TYPES.spearman(), Side.RED, origin);
        var game = Orders.start(foot.state());
        var targets = List.of(FIRST, SECOND);
        var group = Set.of(foot.id());
        assertTrue(compare(game, group, targets, Moment.CURRENT, Set.of()).get(FIRST).isPresent());
        assertTrue(compare(game, group, targets, Moment.CURRENT, Set.of(ship.id())).get(FIRST).isEmpty());
        var griffin = game.world().troops().add(TYPES.griffin(), Side.RED, origin);
        var knight = griffin.state().troops().add(TYPES.knight(), Side.RED, origin);
        var journey = Orders.start(knight.state());
        assertTrue(compare(journey, Set.of(knight.id()), targets, Moment.FULL_TURN, Set.of()).get(FIRST).isPresent());
    }

    private static Map<Cell, OptionalInt> compare(GameState game, Set<UnitId> group, List<Cell> targets,
                                                   Moment moment, Set<UnitId> excluded) {
        var view = Strait.view(game).inspection();
        var origin = game.world().troops().location(group.iterator().next()).orElseThrow();
        var before = game.snapshot();
        var result = AssaultPass.INSTANCE.times(new AssaultTimesQuery(view, origin, group,
                new LinkedHashSet<>(targets), moment, excluded));
        for (var target : targets) {
            var reference = new AssaultQuery(view, origin, group, target, moment, excluded);
            assertEquals(AssaultPass.INSTANCE.analyze(reference).time(), result.get(target), target.toString());
        }
        assertEquals(result, AssaultPass.INSTANCE.times(new AssaultTimesQuery(view, origin, group,
                new LinkedHashSet<>(targets.reversed()), moment, excluded)));
        assertEquals(before, game.snapshot());
        return result;
    }

    private static WorldMapBuilder mountains() {
        var map = AssaultFixtures.mountains(FIRST);
        for (int x = 0; x < 2; x++) {
            for (int y = 0; y < 2; y++) {
                map.terrain(new Cell(SECOND.x() + x, SECOND.y() + y), Terrain.PLAIN);
            }
        }
        return map.place(new MapObject(MapObject.Type.CASTLE, SECOND));
    }

    private static WorldState world(WorldMapBuilder map) {
        var castles = Orders.castles();
        var enemy = castles.get(Orders.ENEMY);
        return new WorldState(map.build(), Map.of(Orders.HOME, castles.get(Orders.HOME), FIRST, enemy,
                SECOND, CastleState.starting(enemy.spec(), Side.CYAN)));
    }
}
