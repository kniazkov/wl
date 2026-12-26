package com.kniazkov.war.session;

import com.kniazkov.war.ai.approach.ApproachPass;
import com.kniazkov.war.ai.approach.ApproachQuery;
import com.kniazkov.war.ai.projection.FighterKnowledge;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.ai.strike.SingleStrikePass;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldSnapshot;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.rules.movement.RouteGroup;
import com.kniazkov.war.rules.movement.RouteSchedule;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Общие эффекты входа в храм и библиотеку в реальном и условном мире. */
final class PresumedVisitsTest {
    private static final Cell ORIGIN = new Cell(23, 28);
    private static final Cell TEMPLE = new Cell(24, 28);
    private static final Cell LIBRARY = new Cell(25, 28);
    private static final Cell NEAR = new Cell(27, 28);

    @Test
    void assaultApproachThroughTempleAndLibraryMatchesActualCommands() {
        var world = corridor();
        var a = world.troops().add(TYPES.knight(), Side.RED, ORIGIN);
        var b = a.state().troops().add(TYPES.spearman(), Side.RED, ORIGIN);
        var game = Orders.start(b.state());
        var snapshot = game.snapshot();
        var position = StrikeSeriesTest.model(game);
        var refs = StrikeSeriesTest.refs(position, ORIGIN);
        var query = new ApproachQuery(position, ORIGIN, refs, Orders.ENEMY, Set.of());
        var approach = ApproachPass.INSTANCE.analyze(query).orElseThrow();
        var arrived = approach.position();
        assertEquals(NEAR, approach.steps().getLast().from());
        assertTrue(arrived.knownLibrary().orElseThrow());
        assertTrue(arrived.inspection().libraryAccess());
        assertTrue(arrived.inspection().library().isEmpty());
        assertTrue(arrived.board().library(Side.RED));
        var waiting = Orders.apply(game, Orders.to(Orders.ENEMY, a.id(), b.id()));
        verifyFighter(arrived, waiting.world(), a.id(), TYPES.knight().code());
        verifyFighter(arrived, waiting.world(), b.id(), TYPES.spearman().code());
        assertTrue(waiting.world().library(Side.RED).isPresent());
        var strike = SingleStrikePass.INSTANCE.analyze(query).orElseThrow();
        var actual = Orders.apply(waiting, Go.INSTANCE);
        var outcome = strike.branches().getFirst().position();
        assertEquals(actual.world().castles().at(Orders.ENEMY).owner(), outcome.ownerAt(Orders.ENEMY).orElseThrow());
        assertTrue(outcome.knownLibrary().orElseThrow());
        assertEquals(snapshot, game.snapshot());
        assertTrue(position.knownLibrary().isEmpty());
    }

    @Test
    void firstAndRepeatedTempleVisitDoesNotInventHistory() {
        var a = corridor().troops().add(TYPES.spearman(), Side.RED, ORIGIN);
        var game = Orders.start(a.state());
        var position = StrikeSeriesTest.model(game);
        var ref = StrikeSeriesTest.refs(position, ORIGIN).iterator().next();
        var first = move(position, ref, TEMPLE);
        var actual = Orders.apply(game, Orders.to(TEMPLE, a.id()));
        assertEquals(4, first.roster().fighter(ref).orElseThrow().model().strength());
        assertEquals(actual.world().unit(a.id()).orElseThrow().temples(),
                first.roster().fighter(ref).orElseThrow().model().temples());
        var back = move(first, ref, ORIGIN);
        var again = move(back, ref, TEMPLE);
        var actualAgain = Orders.apply(Orders.apply(actual, Orders.to(ORIGIN, a.id())), Orders.to(TEMPLE, a.id()));
        assertEquals(4, again.roster().fighter(ref).orElseThrow().model().strength());
        assertEquals(actualAgain.world().unit(a.id()).orElseThrow().remainingMovement(),
                again.roster().fighter(ref).orElseThrow().model().remainingMovement());
        assertEquals(FighterKnowledge.UNKNOWN, again.roster().fighter(ref).orElseThrow().knowledge());
        assertEquals(3, position.roster().fighter(ref).orElseThrow().model().strength());
        var library = move(again, ref, LIBRARY);
        assertTrue(library.knownLibrary().isEmpty());
        assertFalse(library.inspection().libraryAccess());
        var unit = library.roster().fighter(ref).orElseThrow().model();
        assertThrows(IllegalArgumentException.class, () -> library.arrive(List.of(
                new PlacedFighter(unit, NEAR)), List.of(NEAR)));
    }

    @Test
    void hiddenHistoricalVisitsDoNotBecomeKnownConditionalFacts() {
        var hero = corridor().troops().add(TYPES.knight(), Side.RED, ORIGIN);
        var game = Orders.start(hero.state());
        var initial = StrikeSeriesTest.model(game);
        var changed = game.world().withTempleVisited(hero.id(), TEMPLE);
        var data = changed.snapshot();
        var modified = new WorldSnapshot(data.rules(), data.nextUnitId(), data.ruins(), data.units(),
                data.deployment(), data.orders(), Set.of(Side.RED), data.bags(), data.economies());
        var other = game.pickups().afterEvent(Side.RED, WorldState.restore(changed.map(), modified), List.of());
        assertEquals(initial, StrikeSeriesTest.model(other));
        var query = new ApproachQuery(initial, ORIGIN, StrikeSeriesTest.refs(initial, ORIGIN),
                Orders.ENEMY, Set.of());
        var first = ApproachPass.INSTANCE.analyze(query).orElseThrow();
        var hidden = new ApproachQuery(StrikeSeriesTest.model(other), ORIGIN, query.members(), Orders.ENEMY, Set.of());
        assertEquals(first, ApproachPass.INSTANCE.analyze(hidden).orElseThrow());
        assertTrue(first.position().knownLibrary().orElseThrow());
        assertTrue(first.position().inspection().library().isEmpty());
    }

    @Test
    void victoryOnLibraryCellGrantsOnlyConditionalAccess() {
        var map = Orders.map().place(new MapObject(MapObject.Type.LIBRARY, LIBRARY)).build();
        var a = new WorldState(map, Orders.castles()).troops().add(TYPES.knight(), Side.RED, TEMPLE);
        var b = a.state().troops().add(TYPES.spearman(), Side.BLUE, LIBRARY);
        var game = Orders.start(b.state());
        var position = StrikeSeriesTest.model(game);
        var query = new ApproachQuery(position, TEMPLE, StrikeSeriesTest.refs(position, TEMPLE), LIBRARY, Set.of());
        var strike = SingleStrikePass.INSTANCE.analyze(query).orElseThrow();
        for (var branch : strike.branches()) {
            assertEquals(branch.battle().victory(), branch.position().knownLibrary().orElse(false));
            assertTrue(branch.position().inspection().library().isEmpty());
        }
        var actual = Orders.apply(game, Orders.to(LIBRARY, a.id()));
        assertEquals(actual.world().troops().location(a.id()).filter(LIBRARY::equals).isPresent(),
                actual.world().library(Side.RED).isPresent());
    }

    private static PresumedPosition move(PresumedPosition position, FighterRef ref, Cell target) {
        var fighter = position.roster().fighter(ref).orElseThrow();
        var unit = fighter.model();
        var group = new RouteGroup(position.board(), position.actor(), fighter.cell(), List.of(unit));
        var route = new RouteSchedule(group).forecast(target, List.of());
        var points = route.lastStep().orElseThrow().after().get(unit.id());
        return position.arrive(List.of(new PlacedFighter(unit.withRemainingMovement(points), target)), route.path());
    }

    private static void verifyFighter(PresumedPosition position, WorldState actual, UnitId id, String type) {
        var model = position.roster().stack(NEAR).stream().filter(fighter -> fighter.model().type().code().equals(type))
                .findFirst().orElseThrow();
        var unit = actual.unit(id).orElseThrow();
        assertEquals(unit.strength(), model.model().strength());
        assertEquals(unit.remainingMovement(), model.model().remainingMovement());
        assertEquals(unit.temples(), model.model().temples());
        assertEquals(FighterKnowledge.UNKNOWN, model.knowledge());
    }

    private static WorldState corridor() {
        var map = AssaultFixtures.mountains(Orders.ENEMY);
        for (int x = ORIGIN.x(); x <= NEAR.x(); x++) {
            map.terrain(new Cell(x, ORIGIN.y()), Terrain.PLAIN);
        }
        map.place(new MapObject(MapObject.Type.TEMPLE, TEMPLE))
                .place(new MapObject(MapObject.Type.LIBRARY, LIBRARY));
        return AssaultFixtures.world(map, Orders.ENEMY);
    }
}
