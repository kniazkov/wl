package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.graph.PositionGraphPass;
import com.kniazkov.war.ai.pass.PassRequest;
import com.kniazkov.war.ai.tactics.Tactics;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.MarchStage;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.RuinsInspectionView;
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.kniazkov.war.session.Orders.ENEMY;
import static com.kniazkov.war.session.Orders.FIELD;
import static com.kniazkov.war.session.Orders.HOME;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P01: граф сохраняет разрешённые сведения независимо от новых версий и скрытых событий. */
final class PositionGraphTest {
    private static final Cell PRIZE = new Cell(12, 12);
    private static final Cell CORNER = new Cell(13, 13);
    private static final Cell LIBRARY = new Cell(7, 7);
    private static final Cell RUINS = new Cell(19, 19);

    @TempDir
    Path root;

    @Test
    void p011HiddenOrderMoneyBonusesAndMarchDoNotChangeObserversFactsOrTactics() {
        var red = Orders.world().troops().add(TYPES.knight(), Side.RED, FIELD);
        var blue = red.state().troops().add(TYPES.cavalry(), Side.BLUE, new Cell(17, 10));
        var world = blue.state();
        var changed = world.castles().order(Side.RED, HOME, TYPES.spearman())
                .economy().credit(Side.RED, 75).withBonuses(red.id(), List.of(Bonus.COMMAND_2))
                .troops().assign(Side.RED, Set.of(red.id()), List.of(new Cell(11, 10)));
        var first = new SessionPosition(blueTurn(world));
        var second = first.next(blueTurn(changed));
        var before = graph(first, Side.BLUE);
        var after = graph(second, Side.BLUE);
        assertNotEquals(before.key(), after.key());
        assertEquals(before.facts(), after.facts());
        assertEquals(before.turn(), after.turn());
        assertNotEquals(graph(first, Side.RED).facts(), graph(second, Side.RED).facts());
        var owner = graph(second, Side.RED).facts();
        assertSame(TYPES.spearman(), owner.ownCastle(HOME).orElseThrow().order().orElseThrow().type());
        assertEquals(List.of(Bonus.COMMAND_2), owner.ownUnit(red.id()).orElseThrow().unit().bonuses());
        assertEquals(1, owner.ownOrders().size());
        assertTrue(after.facts().ownUnit(red.id()).isEmpty());
        var atlas = new DistanceAtlas(world.map(), 4);
        var snapshot = first.game().snapshot();
        assertEquals(tactical(atlas, first, before), tactical(atlas, second, after));
        assertEquals(tactical(atlas, first, before), tactical(atlas, first, before));
        assertEquals(new ComputerTurn(atlas).next(first.forPlayer(Side.BLUE)),
                new ComputerTurn(atlas).next(second.forPlayer(Side.BLUE)));
        assertSame(snapshot, first.game().snapshot());
    }

    @Test
    void p012TaxEstimateRemainsUnknownUntilCaptureAndSurvivesLossAndReload() throws IOException {
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, PRIZE)).build();
        var first = taxWorld(map, 30, 40);
        var second = taxWorld(map, 40, 30);
        var before = graph(new SessionPosition(blueTurn(first)), Side.BLUE);
        var swapped = graph(new SessionPosition(blueTurn(second)), Side.BLUE);
        assertEquals(before.facts(), swapped.facts());
        for (var site : List.of(HOME, PRIZE)) {
            var town = before.facts().castle(site).orElseThrow();
            assertTrue(town.knownTax().isEmpty());
            assertEquals(35, town.estimatedTax());
        }
        var occupied = first.withCastleOwner(PRIZE, Side.BLUE);
        var captured = graph(new SessionPosition(blueTurn(occupied)), Side.BLUE);
        assertEquals(40, captured.facts().ownCastle(CORNER).orElseThrow().tax());
        var lost = occupied.withCastleOwner(PRIZE, Side.RED);
        var position = new SessionPosition(blueTurn(lost));
        var formerOwner = graph(position, Side.BLUE);
        assertEquals(40, formerOwner.facts().castle(CORNER).orElseThrow().estimatedTax());
        assertEquals(40, formerOwner.facts().castle(PRIZE).orElseThrow().knownTax().orElseThrow());
        var loaded = reload(position.game());
        var restored = graph(loaded, Side.BLUE);
        assertNotEquals(formerOwner.key(), restored.key());
        assertEquals(formerOwner.facts().castle(PRIZE), restored.facts().castle(PRIZE));
        assertEquals(35, before.facts().castle(PRIZE).orElseThrow().estimatedTax());
    }

    @Test
    void oldGraphAndAnswerSurviveTheActualCaptureAndChangeOfTurn() {
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, PRIZE)).build();
        var world = taxWorld(map, 30, 40);
        var actor = world.troops().add(TYPES.cavalry(), Side.RED, new Cell(11, 11));
        var game = Orders.start(actor.state());
        var first = new SessionPosition(game);
        var input = first.forPlayer(Side.RED);
        var response = new PassRequest<>(input.key(), input).run(PositionGraphPass.INSTANCE);
        var graph = response.valueFor(input.key()).orElseThrow();
        var captured = Orders.apply(game, Orders.to(PRIZE, actor.id()));
        var next = first.next(captured);
        assertEquals(TurnPhase.CASTLE_PRODUCTION, next.forPlayer(Side.RED).turn().phase().orElseThrow());
        assertSame(Side.RED, graph(next, Side.RED).facts().ownerAt(CORNER).orElseThrow());
        assertTrue(graph.facts().ownCastle(PRIZE).isEmpty());
        assertEquals(35, graph.facts().castle(PRIZE).orElseThrow().estimatedTax());
        var closed = Orders.apply(captured, CastleCommand.Close.INSTANCE);
        var changed = next.next(Orders.apply(closed, EndTurn.INSTANCE));
        assertEquals(Side.BLUE, changed.forPlayer(Side.BLUE).turn().side().orElseThrow());
        assertTrue(response.valueFor(next.key(Side.RED)).isEmpty());
        assertTrue(response.valueFor(changed.key(Side.BLUE)).isEmpty());
        assertTrue(response.valueFor(first.key(Side.BLUE)).isEmpty());
        assertEquals(graph, response.valueFor(first.key(Side.RED)).orElseThrow());
    }

    @Test
    void keepsVisibleLibraryRecordsOwnUnitLinksAndAbsentOrHiddenObjectsApart() {
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, PRIZE))
                .place(new MapObject(MapObject.Type.LIBRARY, LIBRARY))
                .place(new MapObject(MapObject.Type.RUINS, RUINS)).build();
        var towns = new HashMap<>(Orders.castles());
        var spec = new CastleSpec(40, List.of(TYPES.spearman()), Optional.of(Bonus.DEFENSE_2));
        towns.put(PRIZE, CastleState.neutral(spec, 3));
        var world = new WorldState(map, towns, Map.of(RUINS, new RuinsSpec(TYPES.wizard(), new GoldReward(1200))));
        var knight = world.troops().add(TYPES.knight(), Side.RED, LIBRARY);
        var state = knight.state().withBonuses(knight.id(), List.of(Bonus.COMMAND_2));
        var first = new SessionPosition(Orders.start(state));
        var red = graph(first, Side.RED).facts();
        var blue = graph(first, Side.BLUE).facts();
        assertSame(map, red.map());
        assertNotSame(first.forPlayer(Side.RED).inspection(), red);
        assertEquals(red.ownStack(LIBRARY).orElseThrow().units().getFirst(),
                red.ownUnit(knight.id()).orElseThrow().unit());
        assertThrows(UnsupportedOperationException.class, () -> red.stackMarkers().clear());
        assertThrows(UnsupportedOperationException.class, () -> red.ownStack(LIBRARY).orElseThrow().units().clear());
        assertThrows(UnsupportedOperationException.class, () -> red.ownUnit(knight.id()).orElseThrow()
                .unit().bonuses().clear());
        assertThrows(UnsupportedOperationException.class, () -> red.ownUnit(knight.id()).orElseThrow()
                .unit().temples().clear());
        assertInstanceOf(RuinsInspectionView.Known.class, red.ruins(RUINS).orElseThrow());
        assertNotSame(first.forPlayer(Side.RED).inspection().library().orElseThrow(), red.library().orElseThrow());
        assertEquals(red.castle(CORNER).orElseThrow().libraryEntry(), red.library().orElseThrow().castle(CORNER));
        assertTrue(blue.library().isEmpty());
        assertSame(RuinsInspectionView.UNKNOWN, blue.ruins(RUINS).orElseThrow());
        assertSame(BagInspectionView.HIDDEN, blue.bag(CORNER));
        assertSame(BagInspectionView.ABSENT, blue.bag(FIELD));
        assertTrue(blue.ownerAt(FIELD).isEmpty());
        assertFalse(red.ownCastle(HOME).orElseThrow().order().isPresent());
        assertTrue(red.castle(HOME).isEmpty());
        assertTrue(blue.ownCastle(HOME).isEmpty());
    }

    @Test
    void fixesAvailableMemoryAndDistinguishesZeroFromUnknown() {
        var world = Orders.world();
        var empty = world.economy().spend(Side.RED, world.economy().of(Side.RED).gold());
        var first = new SessionPosition(GameState.start(empty, Side.RED, 17));
        var player = first.forPlayer(Side.RED);
        var sieges = new HashMap<>(Map.of(ENEMY, new Siege(1, 1, 0)));
        var stage = new MarchStage(1, 2, List.of(new MarchStage.Leg(FIELD, ENEMY)));
        var marches = new HashMap<>(Map.of(2L, stage));
        var input = new PlayerPosition(player.key(), player.inspection(), player.turn(),
                Optional.empty(), sieges, marches, Map.of(), Map.of());
        var graph = PositionGraphPass.INSTANCE.analyze(input);
        sieges.clear();
        marches.clear();
        assertEquals(new Siege(1, 1, 0), graph.sieges().get(ENEMY));
        assertEquals(stage, graph.marches().get(2L));
        assertThrows(UnsupportedOperationException.class, () -> graph.sieges().clear());
        assertThrows(UnsupportedOperationException.class, () -> graph.marches().clear());
        assertEquals(0L, graph.facts().gold());
        assertTrue(graph.facts().castle(ENEMY).orElseThrow().knownTax().isEmpty());
        assertTrue(graph.facts().castle(FIELD).isEmpty());
    }

    private static GameState blueTurn(WorldState world) {
        return Orders.advance(Orders.apply(Orders.start(world), EndTurn.INSTANCE));
    }

    private static PositionGraph graph(SessionPosition position, Side side) {
        var player = position.forPlayer(side);
        return new PassRequest<>(player.key(), player).run(PositionGraphPass.INSTANCE)
                .valueFor(player.key()).orElseThrow();
    }

    private static Optional<Tactics.Action> tactical(DistanceAtlas atlas, SessionPosition position,
                                                      PositionGraph graph) {
        return new PassRequest<>(graph.key(), graph.facts())
                .run(new Tactics(atlas, Set.of(), graph))
                .valueFor(position.key(graph.key().observer())).orElseThrow();
    }

    private static WorldState taxWorld(WorldMap map, int home, int prize) {
        var towns = new HashMap<>(Orders.castles());
        towns.put(HOME, CastleState.starting(new CastleSpec(home, List.of(TYPES.spearman())), Side.RED));
        towns.put(PRIZE, CastleState.neutral(new CastleSpec(prize, List.of(TYPES.spearman())), 1));
        return new WorldState(map, towns);
    }

    private SessionPosition reload(GameState game) throws IOException {
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.0", Clock.systemUTC());
            long number = games.create(game);
            try (var queue = games.open(number, SaveFailure::exit)) {
                assertEquals(game.snapshot(), queue.current().game().snapshot());
                return queue.current();
            }
        }
    }
}
