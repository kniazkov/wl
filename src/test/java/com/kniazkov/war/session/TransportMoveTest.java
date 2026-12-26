package com.kniazkov.war.session;

import com.kniazkov.war.ai.approach.RouteReplay;
import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.composition.ActionStatus;
import com.kniazkov.war.ai.ferry.AssaultStep;
import com.kniazkov.war.ai.move.MoveAction;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Транспортное прибытие P14 переисполняет команды на общей условной расстановке. */
final class TransportMoveTest {
    private static final Cell WEST = new Cell(5, 10);
    private static final Cell BERTH = new Cell(6, 10);
    private static final Cell EAST = new Cell(10, 10);
    private static final Cell LIBRARY = new Cell(11, 10);

    @Test
    void shipCarriesTwoPassengersAcrossThenTempleAndLibraryMatchRealCommands() {
        var ship = strait().troops().add(TYPES.ship(), Side.RED, BERTH);
        var knight = ship.state().troops().add(TYPES.knight(), Side.RED, WEST);
        var foot = knight.state().troops().add(TYPES.spearman(), Side.RED, WEST);
        var game = Orders.start(foot.state());
        var snapshot = game.snapshot();
        var model = StrikeSeriesTest.model(game);
        var members = StrikeSeriesTest.refs(model, WEST);
        var carrier = StrikeSeriesTest.refs(model, BERTH).iterator().next();
        var action = new MoveAction(LIBRARY, members);
        var initial = ActionContext.start(model);
        var evaluation = available(action, initial);
        var branch = evaluation.branches().getFirst();
        assertTrue(branch.reserved().containsAll(members));
        assertTrue(branch.reserved().contains(carrier));
        assertTrue(branch.position().knownLibrary().orElseThrow());
        assertTrue(branch.position().inspection().library().isEmpty());
        var refs = Map.of(carrier, ship.id(), ref(model, WEST, TYPES.knight().code()), knight.id(),
                ref(model, WEST, TYPES.spearman().code()), foot.id());
        var actual = Orders.apply(game, Orders.to(BERTH, knight.id(), foot.id()));
        actual = Orders.apply(actual, Orders.to(new Cell(9, 10), ship.id(), knight.id(), foot.id()));
        actual = Orders.apply(actual, Orders.to(EAST, knight.id(), foot.id()));
        actual = Orders.apply(actual, Orders.to(LIBRARY, knight.id(), foot.id()));
        compare(branch.position(), actual.world(), refs);
        assertTrue(actual.world().library(Side.RED).isPresent());
        assertEquals(snapshot, game.snapshot());
        assertEquals(evaluation, available(action, initial));
    }

    @Test
    void stationaryShipIsReservedEvenThoughItHasNotMoved() {
        var ship = strait().troops().add(TYPES.ship(), Side.RED, new Cell(9, 10));
        var a = ship.state().troops().add(TYPES.spearman(), Side.RED, new Cell(9, 10));
        var b = a.state().troops().add(TYPES.archer(), Side.RED, new Cell(9, 10));
        var game = Orders.start(b.state());
        var position = StrikeSeriesTest.model(game);
        var cell = new Cell(9, 10);
        var carrier = ref(position, cell, TYPES.ship().code());
        var first = new MoveAction(EAST, Set.of(ref(position, cell, TYPES.spearman().code())));
        var second = new MoveAction(EAST, Set.of(ref(position, cell, TYPES.archer().code())));
        var context = ActionContext.start(position);
        assertTrue(second.evaluate(context) instanceof ActionEvaluation.Available);
        var moved = available(first, context).branches().getFirst();
        assertTrue(moved.reserved().contains(carrier));
        assertEquals(position.roster().fighter(carrier), moved.position().roster().fighter(carrier));
        var after = context.apply(moved);
        assertTrue(second.evaluate(after) instanceof ActionEvaluation.Rejected);
        var actual = Orders.apply(game, Orders.to(EAST, a.id()));
        compare(after.position(), actual.world(), Map.of(carrier, ship.id(),
                ref(position, cell, TYPES.spearman().code()), a.id(),
                ref(position, cell, TYPES.archer().code()), b.id()));
    }

    @Test
    void griffinRelayKeepsExactRiderPointsAndReservesBothCarriers() {
        var start = new Cell(1, 10);
        var meeting = new Cell(9, 10);
        var target = new Cell(17, 10);
        var world = AssaultFixtures.world(AssaultFixtures.mountains(Orders.ENEMY), Orders.ENEMY);
        var first = world.troops().add(TYPES.griffin(), Side.RED, start);
        var knight = first.state().troops().add(TYPES.knight(), Side.RED, start);
        var second = knight.state().troops().add(TYPES.griffin(), Side.RED, meeting);
        var game = Orders.start(second.state());
        var position = StrikeSeriesTest.model(game);
        var a = ref(position, start, TYPES.griffin().code());
        var b = ref(position, meeting, TYPES.griffin().code());
        var rider = ref(position, start, TYPES.knight().code());
        var action = new MoveAction(target, Set.of(rider));
        var context = ActionContext.start(position);
        var branch = available(action, context).branches().getFirst();
        assertEquals(Set.of(a, b, rider), branch.reserved());
        var actual = Orders.apply(game, Orders.to(meeting, knight.id(), first.id()));
        actual = Orders.apply(actual, Orders.to(target, knight.id(), second.id()));
        compare(branch.position(), actual.world(), Map.of(a, first.id(), b, second.id(), rider, knight.id()));
        assertEquals(0, branch.position().roster().fighter(rider).orElseThrow().model().remainingMovement());
        var blocked = new ActionContext(position, context.budget(), Set.of(b));
        assertEquals(ActionStatus.UNKNOWN, ((ActionEvaluation.Rejected) action.evaluate(blocked)).status());
    }

    @Test
    void knightLeavesShipForGriffinAndOtherPassengerStaysAboard() {
        var start = new Cell(1, 10);
        var meeting = new Cell(9, 10);
        var target = new Cell(16, 16);
        var map = Orders.map().terrain(target, Terrain.MOUNTAINS);
        for (int x = 1; x < 20; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var ship = new WorldState(map.build(), Orders.castles()).troops().add(TYPES.ship(), Side.RED, start);
        var knight = ship.state().troops().add(TYPES.knight(), Side.RED, start);
        var foot = knight.state().troops().add(TYPES.spearman(), Side.RED, start);
        var griffin = foot.state().troops().add(TYPES.griffin(), Side.RED, meeting);
        var game = Orders.start(griffin.state());
        var position = StrikeSeriesTest.model(game);
        var hero = ref(position, start, TYPES.knight().code());
        var boat = ref(position, start, TYPES.ship().code());
        var passenger = ref(position, start, TYPES.spearman().code());
        var bird = ref(position, meeting, TYPES.griffin().code());
        var branch = available(new MoveAction(target, Set.of(hero)), ActionContext.start(position))
                .branches().getFirst();
        assertEquals(Set.of(hero, boat, passenger, bird), branch.reserved());
        assertEquals(meeting, branch.position().roster().fighter(passenger).orElseThrow().cell());
        var actual = Orders.apply(game, Orders.to(meeting, ship.id(), knight.id(), foot.id()));
        actual = Orders.apply(actual, Orders.to(target, knight.id(), griffin.id()));
        compare(branch.position(), actual.world(), Map.of(hero, knight.id(), boat, ship.id(),
                passenger, foot.id(), bird, griffin.id()));
    }

    @Test
    void hiddenFactsCannotChangeTransportAndForgedSchedulesAreRejected() {
        var ship = strait().troops().add(TYPES.ship(), Side.RED, BERTH);
        var knight = ship.state().troops().add(TYPES.knight(), Side.RED, WEST);
        var game = Orders.start(knight.state());
        var position = StrikeSeriesTest.model(game);
        var rider = ref(position, WEST, TYPES.knight().code());
        var carrier = ref(position, BERTH, TYPES.ship().code());
        var action = new MoveAction(EAST, Set.of(rider));
        var expected = action.evaluate(ActionContext.start(position));
        var changed = game.world().withBonuses(knight.id(), List.of(Bonus.FLIGHT)).withRemainingMovement(knight.id(), 0)
                .withRemainingMovement(ship.id(), 1);
        var hidden = game.pickups().afterEvent(Side.RED, changed, List.of());
        assertEquals(expected, action.evaluate(ActionContext.start(StrikeSeriesTest.model(hidden))));
        var id = position.roster().local(rider).orElseThrow();
        var support = position.roster().local(carrier).orElseThrow();
        var step = new AssaultStep(0, WEST, BERTH, Set.of(id), Action.BOARD, Map.of(id, TYPES.knight().movement()));
        assertFalse(new RouteReplay(position, Set.of()).move(step)); // подделана цена посадки
        var paid = Map.of(id, TYPES.knight().movement() - 2);
        assertFalse(new RouteReplay(position, Set.of(support)).move(
                new AssaultStep(0, WEST, BERTH, Set.of(id), Action.BOARD, paid)));
        assertFalse(new RouteReplay(position, Set.of()).move(
                new AssaultStep(1, WEST, BERTH, Set.of(id), Action.BOARD, paid)));
        assertFalse(new RouteReplay(position, Set.of()).move(
                new AssaultStep(0, WEST, BERTH, Set.of(id), Action.ATTACK, paid)));
        var replay = new RouteReplay(position, Set.of());
        assertTrue(replay.move(new AssaultStep(0, WEST, BERTH, Set.of(id), Action.BOARD, paid)));
        assertEquals(Set.of(rider, carrier), replay.resources());
        assertEquals(position, StrikeSeriesTest.model(game));
    }

    private static ActionEvaluation.Available available(MoveAction action, ActionContext context) {
        var result = action.evaluate(context);
        assertTrue(result instanceof ActionEvaluation.Available, result.toString());
        return (ActionEvaluation.Available) result;
    }

    private static FighterRef ref(PresumedPosition position, Cell cell, String code) {
        return position.roster().stack(cell).stream().filter(fighter -> fighter.model().type().code().equals(code))
                .findFirst().orElseThrow().reference();
    }

    private static void compare(PresumedPosition model, WorldState actual, Map<FighterRef, UnitId> identities) {
        identities.forEach((reference, id) -> {
            var fighter = model.roster().fighter(reference).orElseThrow();
            var unit = actual.unit(id).orElseThrow();
            assertEquals(actual.troops().location(id).orElseThrow(), fighter.cell());
            assertEquals(unit.remainingMovement(), fighter.model().remainingMovement());
            assertEquals(unit.temples(), fighter.model().temples());
        });
    }

    private static WorldState strait() {
        var map = AssaultFixtures.mountains(Orders.ENEMY);
        for (var cell : List.of(WEST, EAST, LIBRARY)) {
            map.terrain(cell, Terrain.PLAIN);
        }
        for (int x = BERTH.x(); x < EAST.x(); x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        map.place(new MapObject(MapObject.Type.TEMPLE, EAST)).place(new MapObject(MapObject.Type.LIBRARY, LIBRARY));
        return AssaultFixtures.world(map, Orders.ENEMY);
    }
}
