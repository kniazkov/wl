package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.tactics.Tactics;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Siege;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.kniazkov.war.session.Orders.ENEMY;
import static com.kniazkov.war.session.Orders.HOME;
import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.Strait.view;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Непрерывное противостояние, сбор войск и возобновление операции после загрузки. */
final class SiegeTest {
    private static final Cell TARGET = new Cell(11, 10);
    private static final Cell EAST = new Cell(24, 10);
    private static final Cell SOUTH = new Cell(11, 23);

    @Test
    void startsTwoApproachesAfterThreeFullRoundsAndResumesTheSecond(@TempDir Path root) throws IOException {
        var east = fortress().troops().add(TYPES.cavalry(), Side.RED, EAST);
        var south = east.state().troops().add(TYPES.cavalry(), Side.RED, SOUTH);
        var game = Orders.start(south.state());
        for (int round = 1; round <= 3; round++) {
            assertEquals(round - 1, view(game).sieges().get(TARGET).elapsed(round));
            assertTrue(plan(game, Set.of()).isEmpty());
            game = next(game);
        }
        assertEquals(new Siege(1, 4, 0), view(game).sieges().get(TARGET));
        var one = assertInstanceOf(FieldCommand.MoveTo.class, plan(game, Set.of()).orElseThrow());
        assertEquals(TARGET, one.target());
        var marching = Orders.apply(game, one);
        var two = plan(marching, one.units()).orElseThrow();
        var other = one.units().contains(east.id()) ? south.id() : east.id();
        assertEquals(Orders.to(TARGET, other), two);
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            long id = games.create(marching);
            try (var session = games.open(id, SaveFailure::exit)) {
                var restored = session.current().game();
                assertEquals(marching.snapshot(), restored.snapshot());
                assertEquals(two, plan(restored, one.units()).orElseThrow());
                var together = next(Orders.apply(restored, two));
                var attack = assertInstanceOf(FieldCommand.Continue.class, plan(together, Set.of()).orElseThrow());
                var waiting = Orders.apply(together, attack);
                var ai = new ComputerTurn(new DistanceAtlas(game.world().map(), 4));
                assertEquals(FieldCommand.Go.INSTANCE, ai.next(view(waiting)));
                Orders.apply(waiting, FieldCommand.Go.INSTANCE);
            }
        }
    }

    @Test
    void doesNotSacrificeTheFirstWaveOrCountItTwice() {
        var first = fortress().troops().add(TYPES.cavalry(), Side.RED, new Cell(10, 10));
        var alone = fourth(first.state());
        assertTrue(plan(alone, Set.of()).isEmpty());
        var other = first.state().troops().add(TYPES.cavalry(), Side.RED, SOUTH);
        var ready = fourth(other.state());
        assertEquals(Orders.to(TARGET, other.id()), plan(ready, Set.of()).orElseThrow());
        assertTrue(plan(ready, Set.of(other.id())).isEmpty());
    }

    @Test
    void bringsTheOtherCompanyToTheFrontInsteadOfRetreatingToMeetIt() {
        var near = new Cell(14, 11);
        var east = fortress().troops().add(TYPES.cavalry(), Side.RED, EAST);
        var first = east.state().troops().add(TYPES.cavalry(), Side.RED, near);
        var game = fourth(first.state());
        var approach = plan(game, Set.of()).orElseThrow();
        assertEquals(Orders.to(near, east.id()), approach);
        var joined = next(Orders.apply(game, approach));
        assertEquals(Orders.to(TARGET, first.id(), east.id()), plan(joined, Set.of()).orElseThrow());
    }

    @Test
    void canJoinAForwardGroupWithOtherTroopsAlreadyAtItsSite() {
        var near = new Cell(14, 11);
        var east = fortress().troops().add(TYPES.cavalry(), Side.RED, EAST);
        var first = east.state().troops().add(TYPES.cavalry(), Side.RED, near);
        var guard = first.state().troops().add(TYPES.spearman(), Side.RED, near);
        var rear = guard.state().troops().add(TYPES.spearman(), Side.RED, new Cell(24, 9));
        var game = fourth(rear.state());
        var occupied = Set.of(guard.id(), rear.id());
        assertEquals(Orders.to(near, east.id()), plan(game, occupied).orElseThrow());
    }

    @Test
    void forgetsAnAbandonedSiegeAfterThreeRounds() {
        var first = fortress().troops().add(TYPES.spearman(), Side.RED, new Cell(27, 28));
        var game = Orders.start(first.state());
        var lost = Orders.apply(game, Orders.to(ENEMY, first.id()));
        var third = next(next(lost));
        assertEquals(new Siege(1, 1, 1), view(third).sieges().get(ENEMY));
        var fourth = next(third);
        assertFalse(view(fourth).sieges().containsKey(ENEMY));
        assertEquals(new Siege(1, 4, 0), view(fourth).sieges().get(TARGET));
    }

    @Test
    void actsEarlyWhenAnotherPayrollWouldExhaustTheTreasury() {
        var east = fortress().troops().add(TYPES.cavalry(), Side.RED, EAST);
        var south = east.state().troops().add(TYPES.cavalry(), Side.RED, SOUTH);
        var game = Orders.start(south.state());
        var world = game.world();
        for (int i = 0; i < 2; i++) {
            world = world.troops().add(TYPES.dragon(), Side.RED, new Cell(61, 61)).state();
        }
        var rich = game.pickups().afterEvent(Side.RED, world, List.of());
        var reserve = Set.copyOf(world.snapshot().deployment().at(new Cell(61, 61)).orElseThrow().members());
        assertTrue(plan(rich, reserve).isEmpty());
        var spent = world.economy().spend(Side.RED, view(rich).inspection().gold());
        var poor = rich.pickups().afterEvent(Side.RED, spent, List.of());
        var march = assertInstanceOf(FieldCommand.MoveTo.class, plan(poor, reserve).orElseThrow());
        assertEquals(TARGET, march.target());
    }

    @Test
    void remembersRepulsesOnlyForTheAttackerAndNeverCountsCommandsAsRounds() {
        var first = fortress().troops().add(TYPES.spearman(), Side.RED, new Cell(27, 28));
        var last = first.state().troops().add(TYPES.spearman(), Side.RED, new Cell(27, 28));
        var game = Orders.start(last.state());
        var once = Orders.apply(game, Orders.to(ENEMY, first.id()));
        var twice = Orders.apply(once, Orders.to(ENEMY, last.id()));
        assertEquals(new Siege(1, 1, 2), view(twice).sieges().get(ENEMY));
        assertEquals(new Siege(1, 1, 0), view(twice).sieges().get(TARGET));
        var opponent = new SessionPosition(twice).forPlayer(Side.BLUE);
        assertFalse(opponent.sieges().containsKey(ENEMY));
        assertEquals(new Siege(1, 1, 2), view(next(twice)).sieges().get(ENEMY));
    }

    @Test
    void releasesOneGuardOnlyForAnUnprofitableWeakRaidAfterDesertion() {
        var rear = new Cell(51, 51);
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, rear));
        var towns = new HashMap<>(Orders.castles());
        towns.put(rear, CastleState.starting(towns.get(HOME).spec(), Side.RED));
        var initial = new WorldState(map.build(), towns);
        var game = Orders.start(initial);
        var world = initial.economy().spend(Side.RED, 250);
        for (int i = 0; i < 17; i++) {
            world = world.troops().add(TYPES.archer(), Side.RED, rear).state();
        }
        var guard = world.troops().add(TYPES.dragon(), Side.RED, HOME);
        var pair = guard.state().troops().add(TYPES.dragon(), Side.RED, HOME);
        var site = new Cell(6, 4);
        var unpaid = pair.state().economy().settle(Side.RED, new Random(11)).state();
        assertTrue(unpaid.economy().of(Side.RED).productionBlocked());
        var busy = Set.copyOf(unpaid.snapshot().deployment().at(rear).orElseThrow().members());
        var weak = unpaid.troops().add(TYPES.griffin(), Side.BLUE, site).state();
        var forced = game.pickups().afterEvent(Side.RED, weak, List.of());
        var move = assertInstanceOf(FieldCommand.MoveTo.class, plan(forced, busy).orElseThrow());
        assertEquals(1, move.units().size());
        Orders.apply(forced, move);
        var rich = weak.economy().credit(Side.RED, 100);
        assertTrue(plan(game.pickups().afterEvent(Side.RED, rich, List.of()), busy).isEmpty());
        var strong = unpaid.troops().add(TYPES.dragon(), Side.BLUE, site).state();
        assertTrue(plan(game.pickups().afterEvent(Side.RED, strong, List.of()), busy).isEmpty());
    }

    @Test
    void closesOnlyTheCapturedFront() {
        var army = fortress().troops().add(TYPES.spearman(), Side.RED, new Cell(27, 28));
        var game = fourth(army.state());
        var changed = game.world();
        for (var id : game.world().snapshot().deployment().at(TARGET).orElseThrow().members()) {
            changed = changed.removeUnit(id);
        }
        var taken = changed.withCastleOwner(TARGET, Side.RED);
        var after = game.pickups().afterEvent(Side.RED, taken, List.of());
        assertFalse(view(after).sieges().containsKey(TARGET));
        assertEquals(new Siege(1, 4, 0), view(after).sieges().get(ENEMY));
    }

    private Optional<Command> plan(GameState game, Set<UnitId> busy) {
        var player = new PositionGraph(view(game));
        var tactics = new Tactics(new DistanceAtlas(game.world().map(), 4), busy, player);
        return tactics.analyze(player.facts()).map(Tactics.Action::command);
    }

    private GameState next(GameState game) {
        var blue = Orders.apply(game, EndTurn.INSTANCE);
        return Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
    }

    private GameState fourth(WorldState world) {
        return next(next(next(Orders.start(world))));
    }

    private WorldState fortress() {
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, TARGET));
        var towns = new HashMap<>(Orders.castles());
        towns.put(TARGET, CastleState.neutral(towns.get(HOME).spec(), 1));
        var world = new WorldState(map.build(), towns);
        for (int i = 0; i < 8; i++) {
            world = world.troops().add(TYPES.dragon(), Side.BLUE, ENEMY).state();
        }
        for (int i = 0; i < 4; i++) {
            world = world.troops().add(TYPES.spearman(), Owner.NEUTRAL, TARGET).state();
        }
        return world.troops().add(TYPES.spearman(), Side.RED, HOME).state();
    }
}
