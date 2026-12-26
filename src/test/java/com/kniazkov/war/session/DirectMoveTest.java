package com.kniazkov.war.session;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.composition.ActionStatus;
import com.kniazkov.war.ai.move.DirectMovePass;
import com.kniazkov.war.ai.move.MoveAction;
import com.kniazkov.war.ai.move.MoveQuery;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.response.ResponseEvaluation;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bag;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldSnapshot;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.combat.PlacedFighter;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Прямые небоевые переходы совпадают с обычным исполнителем и сохраняют ограничения ветви. */
final class DirectMoveTest {
    private static final Cell ORIGIN = new Cell(7, 3);
    private static final Cell TEMPLE = new Cell(6, 3);
    private static final Cell LIBRARY = new Cell(5, 3);
    private static final Cell BAG = new Cell(11, 10);
    private static final Cell BEYOND = new Cell(12, 10);

    @Test
    void actualMixedGroupTraversesSitesAndEntersOwnCastle() {
        var world = corridor();
        var hero = world.troops().add(TYPES.knight(), Side.RED, ORIGIN);
        var horse = hero.state().troops().add(TYPES.cavalry(), Side.RED, ORIGIN);
        var game = Orders.start(horse.state());
        var snapshot = game.snapshot();
        var base = StrikeSeriesTest.model(game);
        var members = StrikeSeriesTest.refs(base, ORIGIN);
        var move = DirectMovePass.INSTANCE.analyze(new MoveQuery(base, ORIGIN, members, new Cell(4, 4), Set.of()))
                .move().orElseThrow();
        assertEquals(List.of(TEMPLE, LIBRARY, Orders.HOME), move.steps().stream().map(step -> step.to()).toList());
        assertTrue(move.position().knownLibrary().orElseThrow());
        assertEquals(members, move.resources());
        var actual = Orders.apply(game, Orders.to(new Cell(4, 4), hero.id(), horse.id()));
        compare(move.position(), actual.world(), hero.id());
        compare(move.position(), actual.world(), horse.id());
        assertEquals(snapshot, game.snapshot());
        assertTrue(base.knownLibrary().isEmpty());
        var action = new MoveAction(Orders.HOME, members);
        var context = ActionContext.start(base);
        var evaluated = (ActionEvaluation.Available) action.evaluate(context);
        assertEquals(BigDecimal.ONE, evaluated.branches().getFirst().probability());
        assertEquals(Map.of(Side.RED, 2.0), ((ResponseEvaluation.Outcomes) evaluated.proposal().evaluation())
                .branches().getFirst().changes());
        assertEquals(move.position(), context.apply(evaluated.branches().getFirst()).position());
        assertEquals(ActionStatus.IMPOSSIBLE,
                ((ActionEvaluation.Rejected) action.evaluate(context.apply(evaluated.branches().getFirst()))).status());
    }

    @Test
    void remainingPointsAreIndividualAndNeverRefilledInConditionalTurn() {
        var a = corridor().troops().add(TYPES.knight(), Side.RED, ORIGIN);
        var b = a.state().troops().add(TYPES.cavalry(), Side.RED, ORIGIN);
        var game = Orders.start(b.state());
        var initial = StrikeSeriesTest.model(game);
        var members = StrikeSeriesTest.refs(initial, ORIGIN);
        var knight = initial.roster().stack(ORIGIN).stream().filter(fighter -> fighter.model().type() == TYPES.knight())
                .findFirst().orElseThrow();
        var position = initial.advance(ProjectionDelta.movement(List.of(new PlacedFighter(
                knight.model().withRemainingMovement(2), ORIGIN))));
        var exhausted = move(position, ORIGIN, members, LIBRARY);
        assertEquals(ActionStatus.UNKNOWN, exhausted.status());
        var one = move(position, ORIGIN, members, TEMPLE).move().orElseThrow();
        assertEquals(0, one.position().roster().fighter(knight.reference()).orElseThrow().model().remainingMovement());
        var changed = game.pickups().afterEvent(Side.RED, game.world().withRemainingMovement(a.id(), 2), List.of());
        var actual = Orders.apply(changed, Orders.to(TEMPLE, a.id(), b.id()));
        compare(one.position(), actual.world(), a.id());
        compare(one.position(), actual.world(), b.id());
        assertEquals(7, one.position().roster().fighter(knight.reference()).orElseThrow().model().strength());
    }

    @Test
    void hostileAndFullDestinationsAndReservedMembersAreRejected() {
        var a = Orders.world().troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        var world = a.state();
        for (int i = 0; i < 8; i++) {
            world = world.troops().add(TYPES.spearman(), Side.RED, BAG).state();
        }
        for (int i = 0; i < 32; i++) {
            world = world.troops().add(TYPES.spearman(), Side.RED, Orders.HOME).state();
        }
        var enemy = world.troops().add(TYPES.spearman(), Side.BLUE, BEYOND);
        var position = StrikeSeriesTest.model(Orders.start(enemy.state()));
        var members = StrikeSeriesTest.refs(position, Orders.FIELD);
        assertEquals(ActionStatus.IMPOSSIBLE, move(position, Orders.FIELD, members, BAG).status());
        assertEquals(ActionStatus.IMPOSSIBLE, move(position, Orders.FIELD, members, Orders.HOME).status());
        assertEquals(ActionStatus.IMPOSSIBLE, move(position, Orders.FIELD, members, BEYOND).status());
        assertEquals(ActionStatus.IMPOSSIBLE, move(position, Orders.FIELD, members, Orders.FIELD).status());
        assertEquals(ActionStatus.IMPOSSIBLE, DirectMovePass.INSTANCE.analyze(new MoveQuery(position, Orders.FIELD,
                members, new Cell(9, 10), members)).status());
    }

    @Test
    void occupancyIsRecheckedAfterIndependentFriendlyArrivalAndAtNarrowPassage() {
        var a = Orders.world().troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        var b = a.state().troops().add(TYPES.spearman(), Side.RED, BEYOND);
        var world = b.state();
        for (int i = 0; i < 7; i++) {
            world = world.troops().add(TYPES.spearman(), Side.RED, BAG).state();
        }
        var game = Orders.start(world);
        var position = StrikeSeriesTest.model(game);
        var first = new MoveAction(BAG, StrikeSeriesTest.refs(position, Orders.FIELD));
        var second = new MoveAction(BAG, StrikeSeriesTest.refs(position, BEYOND));
        var context = ActionContext.start(position);
        assertTrue(second.evaluate(context) instanceof ActionEvaluation.Available);
        var result = (ActionEvaluation.Available) first.evaluate(context);
        var after = context.apply(result.branches().getFirst());
        assertEquals(ActionStatus.IMPOSSIBLE, ((ActionEvaluation.Rejected) second.evaluate(after)).status());
        var actual = Orders.apply(game, Orders.to(BAG, a.id()));
        assertEquals(8, actual.world().troops().stackAt(BAG).orElseThrow().members().size());
        assertEquals(8, after.position().roster().stack(BAG).size());
        assertEquals(7, position.roster().stack(BAG).size());
        var corridor = AssaultFixtures.mountains(Orders.ENEMY);
        for (var cell : List.of(Orders.FIELD, BAG, BEYOND)) {
            corridor.terrain(cell, Terrain.PLAIN);
        }
        var narrow = AssaultFixtures.world(corridor, Orders.ENEMY);
        narrow = narrow.troops().add(TYPES.spearman(), Side.RED, Orders.FIELD).state();
        for (int i = 0; i < 8; i++) {
            narrow = narrow.troops().add(TYPES.spearman(), Side.RED, BAG).state();
        }
        var blocked = StrikeSeriesTest.model(Orders.start(narrow));
        assertEquals(ActionStatus.UNKNOWN, move(blocked, Orders.FIELD, StrikeSeriesTest.refs(blocked, Orders.FIELD),
                BEYOND).status());
    }

    @Test
    void pausesAndHiddenHistoryRemainUnknownAndCannotCreateAnotherMove() {
        var a = Orders.world().troops().add(TYPES.knight(), Side.RED, Orders.FIELD);
        var data = a.state().snapshot();
        var changed = new WorldSnapshot(data.rules(), data.nextUnitId(), data.ruins(), data.units(), data.deployment(),
                data.orders(), data.libraryAccess(), Map.of(BAG, new Bag(List.of(Bonus.MOVEMENT))), data.economies());
        var game = Orders.start(WorldState.restore(a.state().map(), changed));
        var base = StrikeSeriesTest.model(game);
        var members = StrikeSeriesTest.refs(base, Orders.FIELD);
        assertEquals(ActionStatus.UNKNOWN, move(base, Orders.FIELD, members, BAG).status());
        var action = new MoveAction(BAG, members);
        assertEquals(ActionStatus.UNKNOWN, ((ActionEvaluation.Rejected) action.evaluate(ActionContext.start(base)))
                .status());
        var privateWorld = game.world().withBonuses(a.id(), List.of(Bonus.FLIGHT)).withRemainingMovement(a.id(), 1);
        var hidden = game.pickups().afterEvent(Side.RED, privateWorld, List.of());
        var target = new Cell(9, 10);
        var first = new MoveAction(target, members).evaluate(ActionContext.start(base));
        assertEquals(first, new MoveAction(target, members)
                .evaluate(ActionContext.start(StrikeSeriesTest.model(hidden))));
        assertFalse(base.roster().stack(Orders.FIELD).isEmpty());
    }

    private static com.kniazkov.war.ai.move.MoveResult move(PresumedPosition position, Cell origin,
                                                           Set<FighterRef> refs, Cell target) {
        return DirectMovePass.INSTANCE.analyze(new MoveQuery(position, origin, refs, target, Set.of()));
    }

    private static WorldState corridor() {
        var map = AssaultFixtures.mountains(Orders.ENEMY);
        for (int x = 5; x <= 7; x++) {
            map.terrain(new Cell(x, 3), Terrain.PLAIN);
        }
        map.place(new MapObject(MapObject.Type.TEMPLE, TEMPLE))
                .place(new MapObject(MapObject.Type.LIBRARY, LIBRARY));
        return AssaultFixtures.world(map, Orders.ENEMY);
    }

    private static void compare(PresumedPosition position, WorldState actual, UnitId id) {
        var unit = actual.unit(id).orElseThrow();
        var cell = actual.troops().location(id).orElseThrow();
        var fighter = position.roster().stack(cell).stream().filter(item -> item.model().type() == unit.type())
                .findFirst().orElseThrow();
        assertEquals(unit.remainingMovement(), fighter.model().remainingMovement());
        assertEquals(unit.strength(), fighter.model().strength());
        assertEquals(unit.temples(), fighter.model().temples());
    }
}
