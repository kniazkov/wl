package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.tactics.Mobilization;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.command.CastleCommand.Production;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.ENEMY;
import static com.kniazkov.war.session.Orders.HOME;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сроки штурма, ограничения тыла и распределение производства между замками. */
final class MobilizationTest {
    private static final Cell FRONT = new Cell(20, 25);
    private static final Cell RAIDER = new Cell(10, 3);

    @Test
    void catapultMustReachTheAssaultIncludingTwoAttackPointsWithinTenTurns() {
        var order = new Production(HOME, Optional.of(TYPES.catapult()), true);
        assertEquals(List.of(order), plan(distant(29), Side.RED));
        assertTrue(plan(distant(30), Side.RED).isEmpty());
    }

    @Test
    void onlyAnEarlierOpponentHasToWaitForOurNewDefender() {
        var arrow = new Production(HOME, Optional.of(TYPES.archer()), true);
        var heavy = new Production(HOME, Optional.of(TYPES.catapult()), true);
        assertEquals(List.of(arrow), plan(raid(Side.BLUE, Side.RED), Side.BLUE));
        assertEquals(List.of(heavy), plan(raid(Side.RED, Side.BLUE), Side.RED));
    }

    @Test
    void onePayrollGoesToTheCloserCastleAlthoughItComesSecond() {
        var choice = new Production(FRONT, Optional.of(TYPES.catapult()), true);
        var world = balanced();
        // При нулевом балансе от четвёртой до десятой выплаты нужны семь раз по восемь.
        assertEquals(List.of(choice), plan(world.economy().spend(Side.RED, 194), Side.RED));
        assertTrue(plan(world.economy().spend(Side.RED, 195), Side.RED).isEmpty());
        assertEquals(2, plan(world.economy().spend(Side.RED, 138), Side.RED).size());
    }

    @Test
    void frontLineCanKeepProducingArchersWhileTheRearStopsItsRepeat() {
        var town = castle(Side.RED, TYPES.archer());
        var world = district(town, town).castles().order(Side.RED, HOME, TYPES.archer())
                .castles().order(Side.RED, FRONT, TYPES.archer());
        var stop = new Production(HOME, Optional.empty(), true);
        assertEquals(List.of(stop), plan(world, Side.RED));
        var game = Orders.start(world);
        var ai = new ComputerTurn(new DistanceAtlas(world.map(), 4));
        assertEquals(stop, ai.next(Strait.view(game)));
        var after = Orders.apply(game, stop);
        var view = Strait.view(after).inspection();
        assertTrue(view.ownCastle(HOME).orElseThrow().order().isEmpty());
        assertEquals(TYPES.archer(), view.ownCastle(FRONT).orElseThrow().order().orElseThrow().type());
        assertTrue(plan(after.world(), Side.RED).isEmpty());
    }

    @Test
    void nearlyCompletedCavalryCanDefendBeforeANewGriffin() {
        var border = castle(Side.BLUE, TYPES.cavalry(), TYPES.griffin(), TYPES.archer());
        var enemy = castle(Side.RED, TYPES.spearman());
        var world = new WorldState(Orders.map().build(), Map.of(HOME, border, ENEMY, enemy))
                .castles().order(Side.BLUE, HOME, TYPES.cavalry())
                .castles().advance(HOME, 1).castles().advance(HOME, 2).castles().advance(HOME, 3);
        var nearby = world.troops().add(TYPES.cavalry(), Side.RED, RAIDER).state();
        assertTrue(plan(nearby, Side.BLUE).isEmpty());
    }

    @Test
    void cheaperAlternativeInsteadOfTheUnaffordableCatapult() {
        var rear = castle(Side.RED, TYPES.archer());
        var front = castle(Side.RED, TYPES.spearman(), TYPES.catapult());
        var world = spend(district(rear, front), 10).castles().order(Side.RED, FRONT, TYPES.catapult());
        assertEquals(List.of(new Production(FRONT, Optional.of(TYPES.spearman()), true)), plan(world, Side.RED));
    }

    @Test
    void keepingTheOriginalPaydayDoesNotCancelAHalfBuiltCatapult() {
        var world = balanced().economy().spend(Side.RED, 194).castles().order(Side.RED, HOME, TYPES.catapult())
                .castles().advance(HOME, 1).castles().advance(HOME, 2);
        assertTrue(plan(world, Side.RED).isEmpty());
        var stop = new Production(HOME, Optional.empty(), true);
        assertEquals(List.of(stop), plan(world.economy().spend(Side.RED, 1), Side.RED));
    }

    @Test
    void transfersOnlyEnoughRearWagesToRestartTheFrontAfterDesertion() {
        var world = frozen();
        var game = Orders.start(world).pickups().afterEvent(Side.RED, world, List.of());
        var ai = new ComputerTurn(new DistanceAtlas(world.map(), 4));
        var release = assertInstanceOf(FieldCommand.Dismiss.class, ai.next(Strait.view(game)));
        assertEquals(3, release.units().size());
        var before = Strait.view(game).inspection();
        for (var id : release.units()) {
            assertEquals(TYPES.archer(), before.ownUnit(id).orElseThrow().unit().type());
        }
        var open = Orders.apply(game, release);
        assertFalse(Strait.view(open).inspection().ownCastle(FRONT).orElseThrow().productionBlocked());
        var command = ai.next(Strait.view(open));
        assertEquals(new Production(FRONT, Optional.of(TYPES.catapult()), true), command);
        Orders.apply(open, command);
    }

    @Test
    void leavesAThreatenedGarrisonAndAnUnblockedSideAlone() {
        var frozen = frozen();
        assertTrue(recovery(frozen.troops().add(TYPES.cavalry(), Side.BLUE, RAIDER).state()).isEmpty());
        var open = frozen.economy().credit(Side.RED, 1).economy().spend(Side.RED, 1);
        assertTrue(recovery(open).isEmpty());
    }

    private Optional<Command> recovery(WorldState world) {
        var view = new PositionInspection(world, Side.RED);
        return new Mobilization(new DistanceAtlas(world.map(), 4), view).recover(Set.of(), Set.of());
    }

    private WorldState frozen() {
        var world = district(castle(Side.RED, TYPES.archer()), castle(Side.RED, TYPES.catapult()));
        for (int i = 0; i < 6; i++) {
            world = world.troops().add(TYPES.elephant(), Side.RED, HOME).state();
            world = world.troops().add(TYPES.archer(), Side.RED, HOME).state();
        }
        var poor = world.economy().spend(Side.RED, 250);
        var unpaid = poor.economy().settle(Side.RED, new Random(11)).state();
        assertTrue(unpaid.economy().of(Side.RED).productionBlocked());
        assertEquals(0, unpaid.economy().current(Side.RED).balance());
        return unpaid;
    }

    private WorldState raid(Side owner, Side opponent) {
        var ours = castle(owner, TYPES.archer(), TYPES.catapult());
        var theirs = castle(opponent, TYPES.spearman());
        var world = new WorldState(Orders.map().build(), Map.of(HOME, ours, ENEMY, theirs));
        return world.troops().add(TYPES.cavalry(), opponent, RAIDER).state();
    }

    private WorldState distant(int steps) {
        var target = new Cell(HOME.x() + 2 + steps, HOME.y());
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, target)).build();
        var towns = Map.of(HOME, castle(Side.RED, TYPES.catapult()), target, castle(Side.BLUE, TYPES.archer()));
        return new WorldState(map, towns);
    }

    private WorldState balanced() {
        var town = castle(Side.RED, TYPES.catapult());
        return spend(district(town, town), 250);
    }

    private WorldState spend(WorldState world, int left) {
        var state = world;
        for (int i = 0; i < 7; i++) {
            state = state.troops().add(TYPES.elephant(), Side.RED, HOME).state();
        }
        assertEquals(0, state.economy().current(Side.RED).balance());
        return state.economy().spend(Side.RED, 250 - left);
    }

    private WorldState district(CastleState rear, CastleState front) {
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, FRONT));
        return new WorldState(map.build(), Map.of(HOME, rear, FRONT, front, ENEMY, Orders.castles().get(ENEMY)));
    }

    private CastleState castle(Side side, UnitType... types) {
        return CastleState.starting(new CastleSpec(35, List.of(types)), side);
    }

    private List<Production> plan(WorldState world, Side side) {
        var view = new PositionInspection(world, side);
        var planner = new Mobilization(new DistanceAtlas(world.map(), 4), view);
        return planner.plan(Set.of(), Set.of(), Set.of());
    }
}
