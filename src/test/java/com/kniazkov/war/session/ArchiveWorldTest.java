package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.command.RecruitmentCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.ruins.BonusReward;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import com.kniazkov.war.core.view.habit.Observation;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.engine.turn.RoundProgress;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

/** Сравниваем возобновлённую партию с непрерывной, включая скрытые сведения и ожидающие решения. */
final class ArchiveWorldTest {
    private static final Cell PORT = new Cell(2, 3);
    private static final Cell PRIZE = new Cell(1, 1);
    private static final Cell TEMPLE = new Cell(9, 8);
    private static final Cell LIBRARY = new Cell(9, 9);
    private static final Cell RUINS = new Cell(11, 10);

    @TempDir
    Path root;

    @Test
    void allSizesKeepFourLayersShipExitsAndHiddenData() throws IOException {
        for (int size : List.of(64, 128, 256)) {
            var map = map(size);
            var castles = new HashMap<>(Orders.castles());
            var neutral = new CastleSpec(37, List.of(Orders.TYPES.archer()), Optional.of(Bonus.DEFENSE_2));
            castles.put(PRIZE, CastleState.neutral(neutral, 3));
            var world = new WorldState(map, castles, ruins(size));
            var guard = world.troops().add(Orders.TYPES.archer(), Owner.NEUTRAL, PRIZE);
            var knight = guard.state().troops().add(Orders.TYPES.knight(), Side.BLUE, LIBRARY);
            var ready = knight.state().withTempleVisited(knight.id(), TEMPLE)
                    .withBonuses(knight.id(), List.of(Bonus.COMMAND_3, Bonus.COMMAND_3)).withRuinsTaken(RUINS);
            var initial = GameState.start(ready, Side.RED, size);
            var loaded = roundTrip(initial);
            var restored = loaded.world().map();
            assertNotSame(map, restored);
            assertEquals(size, restored.size());
            assertEquals(List.of(PORT), restored.shipExits(Orders.HOME));
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    var cell = new Cell(x, y);
                    assertEquals(map.terrain(cell), restored.terrain(cell));
                    assertEquals(map.hasRoad(cell), restored.hasRoad(cell));
                    assertEquals(map.hasBridge(cell), restored.hasBridge(cell));
                    assertEquals(map.objectAt(cell), restored.objectAt(cell));
                }
            }
        }
    }

    private static WorldMap map(int size) {
        var river = new Cell(18, 19);
        var builder = new WorldMapBuilder(size)
                .place(new MapObject(MapObject.Type.CASTLE, Orders.HOME))
                .place(new MapObject(MapObject.Type.CASTLE, Orders.ENEMY))
                .place(new MapObject(MapObject.Type.CASTLE, PRIZE))
                .place(new MapObject(MapObject.Type.LIBRARY, LIBRARY))
                .place(new MapObject(MapObject.Type.TEMPLE, TEMPLE))
                .terrain(PORT, Terrain.WATER).terrain(new Cell(5, 3), Terrain.WATER)
                .shipOutlet(Orders.HOME, PORT).road(new Cell(17, 19)).terrain(river, Terrain.RIVER).bridge(river);
        for (var site : ruins(size).keySet()) {
            builder.place(new MapObject(MapObject.Type.RUINS, site));
        }
        for (Terrain type : Terrain.values()) {
            builder.terrain(new Cell(1 + type.ordinal(), size - 1), type);
        }
        return builder.build();
    }

    private static Map<Cell, RuinsSpec> ruins(int size) {
        return Map.of(RUINS, new RuinsSpec(Orders.TYPES.wizard(), new GoldReward(1200)),
                new Cell(size - 1, size - 1), new RuinsSpec(Orders.TYPES.dragon(), new BonusReward(Bonus.FLIGHT)),
                new Cell(0, 0), new RuinsSpec(Orders.TYPES.demon(), new UnitsReward(Orders.TYPES.demon(), 2)));
    }

    @Test
    void keepsAnArrivingKnightLastEvenWithASmallerNumberAndEqualBonusValue() throws IOException {
        var visitor = Orders.world().troops().add(Orders.TYPES.knight(), Side.RED, new Cell(9, 10));
        var local = visitor.state().troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var world = local.state().withBonuses(visitor.id(), List.of(Bonus.COMMAND_2))
                .withBonuses(local.id(), List.of(Bonus.DEFENSE_2));
        var joined = Orders.apply(Orders.start(world), Orders.to(Orders.FIELD, visitor.id()));
        var loaded = roundTrip(joined);
        var stack = loaded.world().troops().stackAt(Orders.FIELD).orElseThrow();
        assertEquals(List.of(local.id(), visitor.id()), stack.members());
    }

    @Test
    void keepsThePaidKnightWithoutChargingAgain() throws IOException {
        var funded = Orders.world().economy().credit(Side.RED, 5000).economy().credit(Side.BLUE, 5000);
        var game = GameState.start(funded, Side.RED, 17);
        for (int step = 0; step < 300; step++) {
            var turn = game.turn();
            if (turn.phase() == TurnPhase.RECRUITMENT_DECISION && turn.side().orElseThrow() == Side.RED) {
                var offer = roundTrip(game);
                var paid = Orders.apply(offer, RecruitmentCommand.ACCEPT);
                var restored = roundTrip(paid);
                assertEquals(TurnPhase.RECRUITMENT_ARRIVALS, restored.turn().phase());
                var closed = Orders.apply(restored, RecruitmentCommand.CLOSE_ARRIVALS);
                assertEquals(paid.world().economy().of(Side.RED), closed.world().economy().of(Side.RED));
                return;
            }
            game = next(game);
        }
        throw new AssertionError("Не появилось предложение найма");
    }

    private static GameState next(GameState game) {
        return switch (game.turn().phase()) {
            case ORDERS -> game.endTurn(game.turn().side().orElseThrow());
            case RECRUITMENT_DECISION -> game.recruitment().decline(Side.BLUE);
            default -> RoundProgress.INSTANCE.advance(game).state();
        };
    }

    @Test
    void keepsCaptureOrderAndTheMandatoryCastleWindowBehindPickup() throws IOException {
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, PRIZE)).build();
        var castles = new HashMap<>(Orders.castles());
        var spec = new CastleSpec(37, List.of(Orders.TYPES.archer()), Optional.of(Bonus.DEFENSE_2));
        castles.put(PRIZE, CastleState.neutral(spec, 3));
        var world = new WorldState(map, castles);
        var knight = world.troops().add(Orders.TYPES.knight(), Side.RED, new Cell(3, 2));
        var captured = Orders.apply(Orders.start(knight.state()), Orders.to(PRIZE, knight.id()));
        var waiting = roundTrip(captured);
        assertEquals(TurnPhase.PICKUP, waiting.turn().phase());
        var deployment = waiting.snapshot().world().deployment();
        assertEquals(List.of(Orders.HOME, PRIZE), deployment.castlesInCaptureOrder(Side.RED));
        var managing = roundTrip(Orders.apply(waiting, BonusCommand.Answer.TAKE_ALL));
        assertEquals(TurnPhase.CASTLE_PRODUCTION, managing.turn().phase());
        assertEquals(Optional.of(PRIZE), managing.snapshot().pendingCastle());
        var produce = new CastleCommand.Production(PRIZE, Optional.of(Orders.TYPES.archer()), false);
        var ordered = roundTrip(Orders.apply(managing, produce));
        var closed = Orders.apply(ordered, CastleCommand.Close.INSTANCE);
        assertEquals(Orders.TYPES.archer(), closed.world().castles().at(PRIZE).order().orElseThrow().type());
    }

    @Test
    void picksUpAfterShowingTheOriginalRewardExactlyOnce() throws IOException {
        var map = Orders.map().place(new MapObject(MapObject.Type.RUINS, RUINS)).build();
        var world = new WorldState(map, Orders.castles(), Map.of(RUINS, ruins(64).get(RUINS)));
        var hero = world.troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var donor = hero.state().troops().add(Orders.TYPES.knight(), Side.RED, Orders.HOME);
        var before = donor.state().withBonuses(donor.id(), List.of(Bonus.FLIGHT)).troops()
                .removeCasualty(donor.id(), RUINS).withBonuses(hero.id(), List.of(Bonus.COMMAND_1));
        var game = Orders.start(before);
        long gold = game.world().economy().of(Side.RED).gold();
        var won = Orders.apply(game, Orders.to(RUINS, hero.id()));
        var message = roundTrip(won);
        var waiting = roundTrip(Orders.apply(message, GameCommand.CLOSE_REWARD));
        var taken = Orders.apply(waiting, BonusCommand.Answer.TAKE_ALL);
        assertEquals(gold + 1200, taken.world().economy().of(Side.RED).gold());
        assertEquals(won.snapshot().random(), taken.snapshot().random());
    }

    @Test
    void resumesTheRemainingRouteAfterPickup() throws IOException {
        var temple = new Cell(11, 10);
        var target = new Cell(12, 10);
        var map = Orders.map().place(new MapObject(MapObject.Type.TEMPLE, temple)).build();
        var world = new WorldState(map, Orders.castles());
        var red = world.troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var donor = red.state().troops().add(Orders.TYPES.knight(), Side.RED, temple);
        var game = Orders.start(donor.state().withBonuses(donor.id(), List.of(Bonus.FLIGHT)).removeUnit(donor.id()));
        var waiting = Orders.apply(game, Orders.to(target, red.id()));
        var loaded = roundTrip(waiting);
        var continued = Orders.apply(loaded, BonusCommand.Answer.TAKE_ALL);
        assertEquals(Orders.apply(waiting, BonusCommand.Answer.TAKE_ALL).snapshot(), continued.snapshot());
        assertEquals(target, continued.world().troops().location(red.id()).orElseThrow());
        var march = new Observation(Side.RED, HabitAction.MARCH, HabitContext.TRAVEL, 1);
        assertEquals(1, waiting.snapshot().habits().of(Side.BLUE).get(march));
        assertEquals(1, continued.snapshot().habits().of(Side.BLUE).get(march));
    }

    @Test
    void resumesAComputerExchangeAfterTheFirstDrop() throws IOException {
        var game = SessionScenario.orders(Side.BLUE);
        var first = game.world().troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var second = first.state().troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var shield = Bonus.INVULNERABILITY;
        var world = second.state().withBonuses(first.id(), List.of(shield, shield, Bonus.DEFENSE_5))
                .bags().drop(Side.RED, first.id(), Set.of(2));
        var open = game.pickups().afterEvent(Side.RED, world, List.of(Orders.FIELD));
        var ai = new ComputerTurn(new DistanceAtlas(world.map(), 4));
        var dropped = Orders.apply(open, ai.next(Strait.view(open)));
        var loaded = roundTrip(dropped);
        assertEquals(List.of(Bonus.DEFENSE_5, shield), loaded.world().bags().at(Orders.FIELD).orElseThrow().bonuses());
        var resumed = new ComputerTurn(new DistanceAtlas(loaded.world().map(), 4));
        for (int step = 0; step < 2; step++) {
            var next = resumed.next(Strait.view(loaded));
            assertEquals(ai.next(Strait.view(dropped)), next);
            loaded = Orders.apply(loaded, next);
            dropped = Orders.apply(dropped, next);
        }
        assertEquals(BonusCommand.Answer.CLOSE, resumed.next(Strait.view(loaded)));
        assertEquals(dropped.snapshot(), loaded.snapshot());
        assertEquals(List.of(shield), loaded.world().unit(second.id()).orElseThrow().bonuses());
    }

    private GameState roundTrip(GameState game) throws IOException {
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.0", Clock.systemUTC());
            long number = games.create(game);
            try (var queue = games.open(number, SaveFailure::exit)) {
                var loaded = queue.current().game();
                assertEquals(game.snapshot(), loaded.snapshot());
                return loaded;
            }
        }
    }
}
