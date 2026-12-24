package com.kniazkov.war.session;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.MessageView;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.queue.CommandQueue;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Бой требует отдельного решения. Потери и выбытие входят в тот же переход. */
final class BattleCommandTest {
    private static final Cell FRONT = new Cell(27, 27);

    @Test
    void approachPausesUntilExplicitConfirmationAndEmptyCastleConsumesNoDraw() {
        var force = Orders.world().troops().add(Orders.TYPES.griffin(), Side.RED, new Cell(25, 25));
        var game = Orders.start(force.state());
        var waiting = Orders.apply(game, Orders.to(new Cell(29, 29), force.id()));
        assertEquals(Side.BLUE, waiting.world().castles().at(Orders.ENEMY).owner());
        assertTrue(waiting.world().snapshot().orders().orderOf(force.id()).orElseThrow().goal().awaiting());
        assertEquals(game.snapshot().random(), waiting.snapshot().random());
        var victory = Orders.apply(waiting, Go.INSTANCE);
        assertEquals(TurnPhase.VICTORY, victory.turn().phase());
        assertEquals(Orders.ENEMY, victory.world().troops().location(force.id()).orElseThrow());
        assertEquals(10, victory.world().unit(force.id()).orElseThrow().remainingMovement());
        assertEquals(game.snapshot().random(), victory.snapshot().random());
        var position = new SessionPosition(victory);
        assertEquals(new MessageView.Victory(Side.RED), position.forPlayer(Side.RED).pendingDecision().orElseThrow());
        Orders.reject(victory, Side.BLUE, GameCommand.FINISH, RejectionReason.WRONG_SIDE);
        var finished = Orders.apply(victory, GameCommand.FINISH);
        assertEquals(TurnPhase.CLOSED, finished.turn().phase());
        assertThrows(IllegalStateException.class, () -> GameState.restore(finished.world().map(), finished.snapshot()));
    }

    @Test
    void drownedShipAndItsCargoLeaveNoBagAndDrawsAreReproducible() {
        var water = new Cell(11, 10);
        var map = Orders.map().terrain(water, Terrain.WATER).build();
        var ship = new WorldState(map, Orders.castles()).troops().add(Orders.TYPES.ship(), Side.BLUE, water);
        var hero = ship.state().troops().add(Orders.TYPES.knight(), Side.BLUE, water);
        var enemy = hero.state().withBonuses(hero.id(), List.of(Bonus.INVULNERABILITY));
        var infantry = enemy.troops().add(Orders.TYPES.spearman(), Side.RED, Orders.FIELD);
        var rider = infantry.state().troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var force = rider.state().withBonuses(rider.id(), List.of(Bonus.FLIGHT, Bonus.COMMAND_4, Bonus.COMMAND_4));
        var game = Orders.start(force);
        Orders.reject(game, Side.RED, Orders.to(water, infantry.id()), RejectionReason.INVALID_TARGET);
        var command = Orders.to(water, rider.id());
        var won = Orders.apply(game, command);
        assertEquals(Orders.apply(game, command).snapshot(), won.snapshot());
        assertNotEquals(game.snapshot().random().combat(), won.snapshot().random().combat());
        assertEquals(game.snapshot().random().recruitment(), won.snapshot().random().recruitment());
        assertTrue(won.world().unit(hero.id()).isEmpty());
        assertTrue(won.world().unit(ship.id()).isEmpty());
        assertTrue(won.world().bags().at(water).isEmpty());
        assertEquals(Orders.FIELD, won.world().troops().location(infantry.id()).orElseThrow());
    }

    @Test
    void failedSaveRetriesTheSameBattleAndRejectsADuplicateClick() {
        var force = Orders.world().troops().add(Orders.TYPES.archer(), Side.RED, Orders.FIELD);
        var target = new Cell(11, 11);
        var enemy = force.state().troops().add(Orders.TYPES.orc(), Side.BLUE, target);
        var game = Orders.start(enemy.state());
        var saves = new ArrayList<GameSnapshot>();
        try (var queue = new CommandQueue(game, snapshot -> {
            saves.add(snapshot);
            if (saves.size() == 1) {
                throw new IOException("Сбой записи после боя");
            }
        }, failure -> failure.retry())) {
            var key = queue.current().key(Side.RED);
            var click = new CommandRequest(key, Orders.to(target, force.id()));
            var sink = queue.commands(Side.RED);
            var first = sink.submit(click);
            var second = sink.submit(click);
            assertEquals(CommandResult.Applied.INSTANCE, first.toCompletableFuture().join());
            var stale = new CommandResult.Rejected(RejectionReason.STALE_POSITION);
            assertEquals(stale, second.toCompletableFuture().join());
            assertEquals(2, saves.size());
            assertSame(saves.getFirst(), saves.getLast());
            assertSame(saves.getLast(), queue.current().game().snapshot());
            assertNotEquals(game.snapshot().random().combat(), saves.getFirst().random().combat());
        }
    }

    @Test
    void lastCastleDisbandsTheDefenderBeforeRetreat() {
        var hero = Orders.world().troops().add(Orders.TYPES.knight(), Side.BLUE, Orders.ENEMY);
        var defended = hero.state().withBonuses(hero.id(), List.of(Bonus.INVULNERABILITY, Bonus.COMMAND_2));
        var rider = defended.troops().add(Orders.TYPES.knight(), Side.RED, FRONT);
        var game = Orders.start(rider.state().withBonuses(rider.id(), List.of(Bonus.COMMAND_4, Bonus.COMMAND_4)));
        var won = Orders.apply(game, Orders.to(Orders.ENEMY, rider.id()));
        assertEquals(TurnPhase.VICTORY, won.turn().phase());
        assertTrue(won.world().unit(hero.id()).isEmpty());
        assertEquals(List.of(Bonus.COMMAND_2), won.world().bags().at(Orders.ENEMY).orElseThrow().bonuses());
    }

    @Test
    void savedFieldDefenderCanUseTheVacatedOrigin() {
        var target = new Cell(11, 11);
        var knight = Orders.world().troops().add(Orders.TYPES.knight(), Side.BLUE, target);
        var defended = knight.state().withBonuses(knight.id(), List.of(Bonus.INVULNERABILITY, Bonus.DEFENSE_1));
        var rider = defended.troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var game = Orders.start(rider.state().withBonuses(rider.id(), List.of(Bonus.COMMAND_4, Bonus.COMMAND_4)));
        var won = Orders.apply(game, Orders.to(target, rider.id()));
        assertEquals(target, won.world().troops().location(rider.id()).orElseThrow());
        assertEquals(Orders.FIELD, won.world().troops().location(knight.id()).orElseThrow());
        assertEquals(List.of(Bonus.DEFENSE_1), won.world().unit(knight.id()).orElseThrow().bonuses());
    }

    @Test
    void observationDecisionBelongsToTheEliminatedHuman() {
        var third = new Cell(50, 50);
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, third)).build();
        var castles = new HashMap<>(Orders.castles());
        castles.put(third, CastleState.starting(castles.get(Orders.HOME).spec(), Side.GREEN));
        var red = new WorldState(map, castles).troops().add(Orders.TYPES.archer(), Side.RED, FRONT);
        var game = Orders.advance(GameState.start(red.state(), Side.BLUE, 19));
        var lost = Orders.apply(game, Orders.to(Orders.ENEMY, red.id()));
        var shown = new SessionPosition(lost);
        assertEquals(MessageView.Observation.INSTANCE, shown.forPlayer(Side.BLUE).pendingDecision().orElseThrow());
        assertTrue(shown.forPlayer(Side.RED).pendingDecision().isEmpty());
        Orders.reject(lost, Side.RED, GameCommand.OBSERVE, RejectionReason.WRONG_SIDE);
        var watching = Orders.apply(lost, Side.BLUE, GameCommand.OBSERVE);
        assertTrue(watching.turn().canIssueOrders(Side.RED));
        var next = Orders.apply(watching, Side.RED, EndTurn.INSTANCE);
        var closed = Orders.apply(next, Side.BLUE, GameCommand.FINISH);
        assertEquals(TurnPhase.CLOSED, closed.turn().phase());
    }
}
