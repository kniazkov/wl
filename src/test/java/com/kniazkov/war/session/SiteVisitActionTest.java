package com.kniazkov.war.session;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.offense.OffensiveGroup;
import com.kniazkov.war.ai.peaceful.PeacefulAction;
import com.kniazkov.war.ai.peaceful.PeacefulEvaluation;
import com.kniazkov.war.ai.peaceful.PeacefulReason;
import com.kniazkov.war.ai.projection.FighterKnowledge;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import com.kniazkov.war.core.view.habit.Observation;
import com.kniazkov.war.engine.state.WorldSnapshot;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Целевые посещения не меняют физический ключ, правила входа и открытые наблюдения. */
final class SiteVisitActionTest {
    private static final Cell WEST = new Cell(5, 10);
    private static final Cell TEMPLE = new Cell(10, 10);
    private static final Cell LIBRARY = new Cell(11, 10);

    @Test
    void directTempleIsOrdinaryMarchWithConditionalBlessingAndNoSecondEffect() {
        var map = Orders.map().place(new MapObject(MapObject.Type.TEMPLE, TEMPLE));
        var foot = new WorldState(map.build(), Orders.castles()).troops().add(TYPES.spearman(), Side.RED, LIBRARY);
        var game = Orders.start(foot.state());
        var before = game.snapshot();
        var position = StrikeSeriesTest.model(game);
        var visit = visit(position, LIBRARY, TEMPLE, MapObject.Type.TEMPLE);
        var result = visit.detailed(ActionContext.start(position));
        var actual = Orders.apply(game, Orders.to(TEMPLE, foot.id()));
        var arrived = moved(result);
        assertEquals(Set.of(PeacefulReason.TEMPLE), result.reasons());
        compare(arrived, TEMPLE, actual.world(), foot.id());
        var march = new PeacefulAction(visit.group(), TEMPLE, Set.of(PeacefulReason.MARCH), List.of());
        assertEquals(march.evaluate(ActionContext.start(position)), result.action());
        assertEquals(1, new SessionPosition(actual).forPlayer(Side.BLUE).observations()
                .get(new Observation(Side.RED, HabitAction.MARCH, HabitContext.TRAVEL, 1)));
        assertEquals(PeacefulEvaluation.Status.IMPOSSIBLE, visit(arrived, TEMPLE, TEMPLE, MapObject.Type.TEMPLE)
                .detailed(ActionContext.start(arrived)).status());
        var away = moved(visit(arrived, TEMPLE, LIBRARY, MapObject.Type.TEMPLE)
                .detailed(ActionContext.start(arrived)));
        var again = visit(away, LIBRARY, TEMPLE, MapObject.Type.TEMPLE).detailed(ActionContext.start(away));
        assertEquals(Set.of(PeacefulReason.MARCH), again.reasons());
        var actualAgain = Orders.apply(Orders.apply(actual, Orders.to(LIBRARY, foot.id())),
                Orders.to(TEMPLE, foot.id()));
        compare(moved(again), TEMPLE, actualAgain.world(), foot.id());
        assertEquals(before, game.snapshot());
        assertEquals(result, visit.detailed(ActionContext.start(position)));
    }

    @Test
    void strengthCappedAndHiddenPriorVisitDoesNotAlterConditionalProposal() {
        var map = Orders.map().place(new MapObject(MapObject.Type.TEMPLE, TEMPLE));
        var dragon = new WorldState(map.build(), Orders.castles()).troops().add(TYPES.dragon(), Side.RED, LIBRARY);
        var game = Orders.start(dragon.state());
        var position = StrikeSeriesTest.model(game);
        var action = visit(position, LIBRARY, TEMPLE, MapObject.Type.TEMPLE);
        var result = action.detailed(ActionContext.start(position));
        var actual = Orders.apply(game, Orders.to(TEMPLE, dragon.id()));
        compare(moved(result), TEMPLE, actual.world(), dragon.id());
        assertEquals(9, moved(result).roster().stack(TEMPLE).getFirst().model().strength());
        var hidden = game.world().withTempleVisited(dragon.id(), TEMPLE);
        var other = game.pickups().afterEvent(Side.RED, hidden, List.of());
        assertEquals(result, action.detailed(ActionContext.start(StrikeSeriesTest.model(other))));
    }

    @Test
    void libraryWithKnightOpensAccessWithoutInventingContentsAndFootAloneOnlyMarches() {
        var map = Orders.map().place(new MapObject(MapObject.Type.LIBRARY, LIBRARY));
        var world = new WorldState(map.build(), Orders.castles());
        var foot = world.troops().add(TYPES.spearman(), Side.RED, TEMPLE);
        var knight = foot.state().troops().add(TYPES.knight(), Side.RED, TEMPLE);
        var game = Orders.start(knight.state());
        var position = StrikeSeriesTest.model(game);
        var action = visit(position, TEMPLE, LIBRARY, MapObject.Type.LIBRARY);
        var result = action.detailed(ActionContext.start(position));
        assertEquals(Set.of(PeacefulReason.LIBRARY), result.reasons());
        assertTrue(moved(result).knownLibrary().orElseThrow());
        assertTrue(moved(result).inspection().library().isEmpty());
        var actual = Orders.apply(game, Orders.to(LIBRARY, knight.id(), foot.id()));
        assertTrue(actual.world().library(Side.RED).isPresent());
        var lone = Orders.start(foot.state());
        var loneModel = StrikeSeriesTest.model(lone);
        var denied = visit(loneModel, TEMPLE, LIBRARY, MapObject.Type.LIBRARY)
                .detailed(ActionContext.start(loneModel));
        assertEquals(Set.of(PeacefulReason.MARCH), denied.reasons());
        assertTrue(moved(denied).knownLibrary().isEmpty());
        assertFalse(Orders.apply(lone, Orders.to(LIBRARY, foot.id())).world().library(Side.RED).isPresent());
        assertTrue(position.knownLibrary().isEmpty());
    }

    @Test
    void hiddenReaderAndPreviouslyReadLibraryDoNotCreateAdditionalKnownEffects() {
        var map = Orders.map().place(new MapObject(MapObject.Type.LIBRARY, LIBRARY));
        var hero = new WorldState(map.build(), Orders.castles()).troops().add(TYPES.knight(), Side.RED, TEMPLE);
        var game = Orders.start(hero.state());
        var position = StrikeSeriesTest.model(game);
        var action = visit(position, TEMPLE, LIBRARY, MapObject.Type.LIBRARY);
        var context = ActionContext.start(position);
        var result = action.detailed(context);
        var data = game.world().snapshot();
        var hidden = new WorldSnapshot(data.rules(), data.nextUnitId(), data.ruins(), data.units(),
                data.deployment(), data.orders(), Set.of(Side.RED), data.bags(), data.economies());
        var other = game.pickups().afterEvent(Side.RED, WorldState.restore(game.world().map(), hidden), List.of());
        assertEquals(result, action.detailed(ActionContext.start(StrikeSeriesTest.model(other))));
        var after = context.apply(((ActionEvaluation.Available) result.action()).branches().getFirst());
        assertEquals(PeacefulEvaluation.Status.STALE, action.detailed(after).status());
        var away = moved(visit(after.position(), LIBRARY, TEMPLE, MapObject.Type.LIBRARY)
                .detailed(ActionContext.start(after.position())));
        var again = visit(away, TEMPLE, LIBRARY, MapObject.Type.LIBRARY).detailed(ActionContext.start(away));
        assertEquals(Set.of(PeacefulReason.MARCH), again.reasons());
        assertTrue(moved(again).knownLibrary().orElseThrow());
        assertTrue(moved(again).inspection().library().isEmpty());
    }

    @Test
    void transportVisitReservesCarrierAndRetainsIntermediateTempleExactlyOnce() {
        var map = AssaultFixtures.mountains(Orders.ENEMY);
        for (var cell : List.of(WEST, TEMPLE, LIBRARY)) {
            map.terrain(cell, Terrain.PLAIN);
        }
        var berth = new Cell(6, 10);
        for (int x = berth.x(); x < TEMPLE.x(); x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        map.place(new MapObject(MapObject.Type.TEMPLE, TEMPLE)).place(new MapObject(MapObject.Type.LIBRARY, LIBRARY));
        var ship = AssaultFixtures.world(map, Orders.ENEMY).troops().add(TYPES.ship(), Side.RED, berth);
        var hero = ship.state().troops().add(TYPES.knight(), Side.RED, WEST);
        var game = Orders.start(hero.state());
        var position = StrikeSeriesTest.model(game);
        var result = visit(position, WEST, LIBRARY, MapObject.Type.LIBRARY).detailed(ActionContext.start(position));
        assertEquals(Set.of(PeacefulReason.LIBRARY), result.reasons());
        assertTrue(result.move().orElseThrow().resources().containsAll(StrikeSeriesTest.refs(position, berth)));
        var actual = Orders.apply(game, Orders.to(berth, hero.id()));
        actual = Orders.apply(actual, Orders.to(new Cell(9, 10), ship.id(), hero.id()));
        actual = Orders.apply(actual, Orders.to(TEMPLE, hero.id()));
        actual = Orders.apply(actual, Orders.to(LIBRARY, hero.id()));
        compare(moved(result), LIBRARY, actual.world(), hero.id());
        assertEquals(Set.of(TEMPLE), moved(result).roster().stack(LIBRARY).getFirst().model().temples());
        assertTrue(moved(result).knownLibrary().orElseThrow());
        assertTrue(moved(result).inspection().library().isEmpty());
    }

    private static PeacefulAction visit(PresumedPosition position, Cell from, Cell to, MapObject.Type type) {
        return PeacefulAction.visit(new OffensiveGroup(from, StrikeSeriesTest.refs(position, from)), to, type);
    }

    private static PresumedPosition moved(PeacefulEvaluation result) {
        assertEquals(PeacefulEvaluation.Status.AVAILABLE, result.status());
        return ((ActionEvaluation.Available) result.action()).branches().getFirst().position();
    }

    private static void compare(PresumedPosition position, Cell cell, WorldState actual, UnitId id) {
        var model = position.roster().stack(cell).getFirst();
        var unit = actual.unit(id).orElseThrow();
        assertEquals(unit.strength(), model.model().strength());
        assertEquals(unit.remainingMovement(), model.model().remainingMovement());
        assertEquals(unit.temples(), model.model().temples());
        assertEquals(FighterKnowledge.UNKNOWN, model.knowledge());
        assertEquals(cell, actual.troops().location(id).orElseThrow());
    }
}
