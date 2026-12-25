package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Показ отражает только уже подтверждённые переходы. */
final class MoveEventTest {
    @Test
    void publishesOnlyWalkedCellsAfterSavingAndNeverReplaysOnLoad() {
        var force = Orders.world().troops().add(Orders.TYPES.griffin(), Side.RED, new Cell(25, 25));
        var session = new GameSession(Orders.start(force.state()));
        var waiting = commit(session, Orders.to(Orders.ENEMY, force.id()));
        var walk = assertInstanceOf(MoveEvent.Walk.class, waiting.events().getFirst());
        assertEquals(new Cell(25, 25), walk.origin());
        assertEquals(List.of(new Cell(26, 26), new Cell(27, 27)), walk.steps());
        assertEquals(Side.BLUE, waiting.game().world().castles().at(Orders.ENEMY).owner());
        assertTrue(waiting.forPlayer(Side.RED).inspection().ownOrders().getFirst().order().goal().awaiting());
        var reloaded = new GameSession(GameState.restore(waiting.game().world().map(), waiting.game().snapshot()));
        assertTrue(reloaded.current().events().isEmpty());
        var taken = commit(reloaded, FieldCommand.Go.INSTANCE);
        assertEquals(List.of(new MoveEvent.Fight(Side.RED, Orders.ENEMY, false, true, 0, 0)), taken.events());
        assertEquals(Side.RED, taken.game().world().castles().at(Orders.ENEMY).owner());
    }

    @Test
    void collectionPublishesOnlyContinuationOfTheWalk() {
        var temple = new Cell(11, 10);
        var target = new Cell(12, 10);
        var map = Orders.map().place(new MapObject(MapObject.Type.TEMPLE, temple)).build();
        var world = new WorldState(map, Orders.castles());
        var red = world.troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var donor = red.state().troops().add(Orders.TYPES.knight(), Side.RED, temple);
        var start = donor.state().withBonuses(donor.id(), List.of(Bonus.FLIGHT)).removeUnit(donor.id());
        var session = new GameSession(Orders.start(start));
        var first = commit(session, Orders.to(target, red.id()));
        assertEquals(List.of(new MoveEvent.Walk(Side.RED, Orders.FIELD, List.of(Orders.TYPES.knight()),
                List.of(temple))), first.events());
        var second = commit(session, BonusCommand.Answer.TAKE_ALL);
        assertEquals(List.of(new MoveEvent.Walk(Side.RED, temple, List.of(Orders.TYPES.knight()),
                List.of(target))), second.events());
        assertTrue(commit(session, EndTurn.INSTANCE).events().isEmpty());
    }

    @Test
    void computerIssuesProductionMovesConfirmsAndHandsOver() {
        var force = Orders.world().troops().add(Orders.TYPES.griffin(), Side.RED, new Cell(25, 25));
        var session = new GameSession(Orders.advance(GameState.start(force.state(), Side.BLUE, 17)));
        var ai = new ComputerTurn(new DistanceAtlas(force.state().map(), 2));
        var production = ai.next(session.current().forPlayer(Side.RED));
        assertInstanceOf(CastleCommand.Production.class, production);
        var building = commit(session, production);
        var march = ai.next(building.forPlayer(Side.RED));
        assertEquals(new FieldCommand.MoveTo(Set.of(force.id()), Orders.ENEMY), march);
        var stopped = commit(session, march);
        assertEquals(FieldCommand.Go.INSTANCE, ai.next(stopped.forPlayer(Side.RED)));
        assertEquals(EndTurn.INSTANCE, ai.next(stopped.forPlayer(Side.RED)));
    }

    @Test
    void computerCannotLoopOnAnUnchangedOrder() {
        var position = new SessionPosition(SessionScenario.orders(Side.BLUE)).forPlayer(Side.RED);
        var ai = new ComputerTurn(new DistanceAtlas(position.inspection().map(), 2));
        assertInstanceOf(CastleCommand.Production.class, ai.next(position));
        assertInstanceOf(FieldCommand.Continue.class, ai.next(position));
        assertInstanceOf(FieldCommand.Continue.class, ai.next(position));
        assertEquals(EndTurn.INSTANCE, ai.next(position));
    }

    @Test
    void groundTroopsBypassCloserCastleAcrossWater() {
        var island = new Cell(14, 10);
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, island));
        for (int x = 13; x <= 16; x++) {
            for (int y = 9; y <= 12; y++) {
                if (x == 13 || x == 16 || y == 9 || y == 12) {
                    map.terrain(new Cell(x, y), Terrain.WATER);
                }
            }
        }
        var castles = new HashMap<>(Orders.castles());
        castles.put(island, CastleState.neutral(castles.get(Orders.HOME).spec(), 1));
        var world = new WorldState(map.build(), castles);
        var foot = world.troops().add(Orders.TYPES.spearman(), Side.RED, Orders.FIELD);
        var start = Orders.advance(GameState.start(foot.state(), Side.BLUE, 23));
        var view = new SessionPosition(start).forPlayer(Side.RED);
        var ai = new ComputerTurn(new DistanceAtlas(world.map(), 2));
        assertInstanceOf(CastleCommand.Production.class, ai.next(view));
        assertEquals(Orders.to(Orders.ENEMY, foot.id()), ai.next(view));
    }

    private SessionPosition commit(GameSession session, Command command) {
        var old = session.current();
        var request = new CommandRequest(old.key(Side.RED), command);
        assertTrue(session.prepare(Side.RED, request).isEmpty());
        assertEquals(old, session.current());
        assertEquals(CommandResult.Applied.INSTANCE, session.confirm(session.pendingSave().orElseThrow()));
        return session.current();
    }
}
