package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.tactics.Tactics;
import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.MarchStage;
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
import static com.kniazkov.war.session.Strait.view;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Память действующих приказов после настоящего хода и восстановления из снимка. */
final class MarchHistoryTest {
    @Test
    void fixesArrivalOnDepartureAndDoesNotExtendItWhenTheOrderIsRepeated() {
        var force = Orders.world().troops().add(TYPES.catapult(), Side.RED, FIELD);
        var first = Orders.apply(Orders.start(force.state()), Orders.to(ENEMY, force.id()));
        var stage = new MarchStage(1, 6, List.of(new MarchStage.Leg(FIELD, ENEMY)));
        assertEquals(stage, stage(first));
        assertTrue(new SessionPosition(first).forPlayer(Side.BLUE).marches().isEmpty());
        var second = Orders.apply(next(first), new FieldCommand.Continue(force.id()));
        assertEquals(stage, stage(second));
        var later = Orders.apply(next(next(second)), Orders.to(ENEMY, force.id()));
        assertEquals(stage, stage(later));
        assertEquals(Set.of(2L), view(later).marches().keySet());
        var stopped = Orders.apply(later, new CancelOrder(Set.of(force.id())));
        assertTrue(view(stopped).marches().isEmpty());
    }

    @Test
    void recordsTheTurnOnlyOnLeavingTheActualPivot() {
        var force = Orders.world().troops().add(TYPES.catapult(), Side.RED, FIELD);
        var first = Orders.apply(Orders.start(force.state()), Orders.to(ENEMY, force.id()));
        var pivot = view(first).inspection().ownOrders().getFirst().origin();
        var assigned = Orders.apply(first, Orders.to(HOME, force.id()));
        assertEquals(stage(first), stage(assigned));
        var turned = Orders.apply(next(assigned), new FieldCommand.Continue(force.id()));
        assertEquals(2, stage(turned).began());
        assertEquals(List.of(new MarchStage.Leg(FIELD, ENEMY), new MarchStage.Leg(pivot, HOME)),
                stage(turned).legs());
        var field = Orders.apply(next(turned), Orders.to(new Cell(34, 30), force.id()));
        assertTrue(view(field).marches().isEmpty());
    }

    @Test
    void splitDetachmentDoesNotInheritTheJointSchedule() {
        var slow = Orders.world().troops().add(TYPES.catapult(), Side.RED, FIELD);
        var fast = slow.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var first = Orders.apply(Orders.start(fast.state()), Orders.to(ENEMY, slow.id(), fast.id()));
        assertEquals(6, stage(first).deadline());
        var alone = Orders.apply(next(first), Orders.to(ENEMY, fast.id()));
        assertEquals(Set.of(2L), view(alone).marches().keySet());
        var own = view(alone).marches().get(2L);
        assertEquals(2, own.began());
        assertEquals(4, own.deadline());
    }

    @Test
    void standingStillAndFinishingAVisitLeaveNoMarch() {
        var force = Orders.world().troops().add(TYPES.knight(), Side.RED, new Cell(12, 12));
        var start = Orders.start(force.state());
        var spent = Orders.apply(start, Orders.to(new Cell(18, 18), force.id()));
        var waiting = Orders.apply(spent, Orders.to(HOME, force.id()));
        assertTrue(view(waiting).marches().isEmpty());
        var walking = Orders.apply(next(waiting), new FieldCommand.Continue(force.id()));
        assertEquals(2, stage(walking).began());
        var closer = Orders.apply(next(walking), new FieldCommand.Continue(force.id()));
        var arrived = Orders.apply(next(closer), new FieldCommand.Continue(force.id()));
        assertTrue(view(arrived).marches().isEmpty());
    }

    @Test
    void theSameColumnPrefersTheOtherCastleOnlyAfterLosingItsLeadTime(@TempDir Path root) throws IOException {
        var west = new Cell(10, 16);
        var east = new Cell(33, 16);
        var force = twoFronts(west, east).troops().add(TYPES.catapult(), Side.RED, new Cell(25, 16));
        var first = Orders.apply(Orders.start(force.state()), Orders.to(west, force.id()));
        var second = next(first);
        var atlas = new DistanceAtlas(second.world().map(), 2);
        // Оба замка теперь на одинаковом расстоянии. Производство на востоке чуть выгоднее.
        var ordinary = new Tactics(atlas, Set.of()).analyze(view(second).inspection()).orElseThrow();
        assertEquals(Optional.of(east), ordinary.destination());
        var expected = new FieldCommand.Continue(force.id());
        assertEquals(expected, choice(atlas, second).command());
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            try (var queue = games.open(games.create(second), SaveFailure::exit)) {
                var restored = queue.current().game();
                assertEquals(expected, choice(atlas, restored).command());
                assertEquals(Optional.of(east), choice(atlas, next(restored)).destination());
            }
        }
    }

    @Test
    void captureByAnotherCompanyEndsTheMarchEvenIfTheOrderRemains() {
        var west = new Cell(10, 16);
        var first = twoFronts(west, ENEMY).troops().add(TYPES.catapult(), Side.RED, new Cell(25, 16));
        var other = first.state().troops().add(TYPES.knight(), Side.RED, new Cell(9, 16));
        var active = Orders.apply(Orders.start(other.state()), Orders.to(west, first.id()));
        assertEquals(west, stage(active).target());
        var taken = Orders.apply(active, Orders.to(west, other.id()));
        assertTrue(view(taken).marches().isEmpty());
        assertEquals(1, view(taken).inspection().ownOrders().size());
    }

    private Tactics.Action choice(DistanceAtlas atlas, GameState game) {
        var player = new PositionGraph(view(game));
        return new Tactics(atlas, Set.of(), player).analyze(player.facts()).orElseThrow();
    }

    private WorldState twoFronts(Cell west, Cell east) {
        var builder = new WorldMapBuilder(64);
        for (var site : List.of(HOME, west, east)) {
            builder.place(new MapObject(MapObject.Type.CASTLE, site));
        }
        var left = new CastleSpec(35, List.of(TYPES.minotaur()));
        var right = new CastleSpec(35, List.of(TYPES.giant()));
        return new WorldState(builder.build(), Map.of(HOME, Orders.castles().get(HOME),
                west, CastleState.starting(left, Side.BLUE), east, CastleState.starting(right, Side.BLUE)));
    }

    private MarchStage stage(GameState game) {
        var player = new PositionGraph(view(game));
        var number = player.facts().ownOrders().getFirst().order().sequence();
        return player.marches().get(number);
    }

    private GameState next(GameState game) {
        var blue = Orders.apply(game, EndTurn.INSTANCE);
        return Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
    }
}
