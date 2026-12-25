package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.tactics.Tactics;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.ruins.BonusReward;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.ENEMY;
import static com.kniazkov.war.session.Orders.FIELD;
import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.Strait.view;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Решения по открытому осмотру. Приказы исполняются с повторной загрузкой позиции. */
final class VisitsTest {
    private static final Cell RUINS = new Cell(13, 10);
    private static final Cell LIBRARY = new Cell(11, 10);
    private static final RuinsSpec GOLD = new RuinsSpec(TYPES.wizard(), new GoldReward(1200));
    private static final RuinsSpec FLIGHT = new RuinsSpec(TYPES.dragon(), new BonusReward(Bonus.FLIGHT));

    @Test
    void takesABlessingBeforeTheAssaultAndUsesTheRemainingMovement() {
        var temple = new Cell(26, 27);
        var map = Orders.map().place(new MapObject(Type.TEMPLE, temple));
        var world = new WorldState(map.build(), Orders.castles());
        var guard = world.troops().add(TYPES.catapult(), Side.BLUE, ENEMY);
        var army = guard.state().troops().add(TYPES.catapult(), Side.RED, new Cell(25, 28));
        var game = Orders.start(army.state());
        var ai = new ComputerTurn(new DistanceAtlas(game.world().map(), 4));
        var prepared = Orders.apply(game, ai.next(view(game)));
        var visit = ai.next(view(prepared));
        assertEquals(Orders.to(temple, army.id()), visit);
        var blessed = Orders.apply(prepared, visit);
        assertEquals(9, blessed.world().unit(army.id()).orElseThrow().strength());
        var attack = ai.next(view(blessed));
        assertEquals(Orders.to(ENEMY, army.id()), attack);
        Orders.apply(blessed, attack);
    }

    @Test
    void skipsAVisitedTempleAndNeverSendsADragonForAPlusOne() {
        var temple = new Cell(11, 10);
        var map = Orders.map().place(new MapObject(Type.TEMPLE, temple));
        var world = defended(new WorldState(map.build(), Orders.castles()));
        var dragon = world.troops().add(TYPES.dragon(), Side.RED, FIELD);
        assertTrue(plan(Orders.start(dragon.state())).isEmpty());
        var foot = dragon.state().troops().add(TYPES.archer(), Side.RED, FIELD);
        assertEquals(Orders.to(temple, dragon.id(), foot.id()), plan(Orders.start(foot.state())).orElseThrow());
        var visited = foot.state().withTempleVisited(foot.id(), temple);
        assertTrue(plan(Orders.start(visited)).isEmpty());
    }

    @Test
    void canRegroupAtADistantTempleAfterReceivingTheBlessing() {
        var temple = new Cell(20, 10);
        var map = Orders.map().place(new MapObject(Type.TEMPLE, temple));
        var world = defended(new WorldState(map.build(), Orders.castles()));
        var ready = world.troops().add(TYPES.archer(), Side.RED, temple);
        var foot = ready.state().troops().add(TYPES.archer(), Side.RED, FIELD);
        var game = Orders.start(foot.state().withTempleVisited(foot.id(), temple));
        var move = plan(game).orElseThrow();
        assertEquals(Orders.to(temple, foot.id()), move);
        var after = Orders.apply(game, move);
        assertEquals(temple, view(after).inspection().ownOrders().getFirst().order().destination());
    }

    @Test
    void identicalSightLeadsToTheSameLibraryAndTheBookChangesTheDecision() {
        var cash = reader(GOLD);
        var flight = reader(FLIGHT);
        assertEquals(RuinsInspectionView.UNKNOWN, view(cash).inspection().ruins(RUINS).orElseThrow());
        var read = assertInstanceOf(FieldCommand.MoveTo.class, plan(cash).orElseThrow());
        assertEquals(LIBRARY, read.target());
        assertEquals(read, plan(flight).orElseThrow());
        var informed = Orders.apply(cash, read);
        assertTrue(view(informed).inspection().library().isPresent());
        assertEquals(new FieldCommand.MoveTo(read.units(), RUINS), plan(informed).orElseThrow());
        assertTrue(plan(Orders.apply(flight, read)).isEmpty());
        assertTrue(new SessionPosition(informed).forPlayer(Side.BLUE).inspection().library().isEmpty());
    }

    @Test
    void confirmsASupportedKnightAndNeverRepeatsTheReward() {
        var knight = world(GOLD, false).troops().add(TYPES.knight(), Side.RED, FIELD);
        var first = knight.state().troops().add(TYPES.dragon(), Side.RED, FIELD);
        var last = first.state().troops().add(TYPES.dragon(), Side.RED, FIELD);
        var game = Orders.start(last.state());
        var command = plan(game).orElseThrow();
        assertEquals(Orders.to(RUINS, knight.id(), first.id(), last.id()), command);
        var waiting = Orders.apply(game, command);
        var confirm = new ComputerTurn(new DistanceAtlas(game.world().map(), 4)).next(view(waiting));
        assertEquals(FieldCommand.Go.INSTANCE, confirm);
        var won = Orders.apply(waiting, confirm);
        var done = Orders.apply(won, GameCommand.CLOSE_REWARD);
        assertEquals(view(game).inspection().gold() + 1200, view(done).inspection().gold());
        assertTrue(done.world().ruinsTaken(RUINS));
        assertTrue(plan(done).isEmpty());
    }

    @Test
    void reconsidersTheRiskAtTheEntrance() {
        var knight = world(FLIGHT, false).troops().add(TYPES.knight(), Side.RED, FIELD);
        var game = Orders.start(knight.state());
        var waiting = Orders.apply(game, Orders.to(RUINS, knight.id()));
        var cancel = new ComputerTurn(new DistanceAtlas(game.world().map(), 4)).next(view(waiting));
        assertEquals(new CancelOrder(Set.of(knight.id())), cancel);
        Orders.apply(waiting, cancel);
    }

    @Test
    void noDetourToALibraryWhenThereIsNothingLeftToDiscover() {
        var empty = world(GOLD, true).withRuinsTaken(RUINS);
        var knight = empty.troops().add(TYPES.knight(), Side.RED, FIELD);
        assertTrue(plan(Orders.start(knight.state())).isEmpty());
    }

    @Test
    void anEscortAloneCannotReadOrExplore() {
        var army = world(GOLD, true).troops().add(TYPES.archer(), Side.RED, FIELD);
        assertTrue(plan(Orders.start(army.state())).isEmpty());
    }

    @Test
    void reservesTheSameRuinsForOneExpedition() {
        var knight = world(GOLD, false).troops().add(TYPES.knight(), Side.RED, new Cell(3, 25));
        var other = knight.state().troops().add(TYPES.knight(), Side.RED, new Cell(40, 35));
        var world = other.state().withBonuses(knight.id(), List.of(Bonus.COMMAND_4))
                .withBonuses(other.id(), List.of(Bonus.COMMAND_4));
        var game = Orders.start(world);
        var first = assertInstanceOf(FieldCommand.MoveTo.class, plan(game).orElseThrow());
        assertEquals(RUINS, first.target());
        var after = Orders.apply(game, first);
        var next = new Tactics(new DistanceAtlas(world.map(), 4), first.units());
        assertTrue(next.analyze(view(after).inspection()).isEmpty());
    }

    private GameState reader(RuinsSpec spec) {
        return Orders.start(world(spec, true).troops().add(TYPES.knight(), Side.RED, FIELD).state());
    }

    private WorldState world(RuinsSpec spec, boolean library) {
        var map = Orders.map().place(new MapObject(Type.RUINS, RUINS));
        if (library) {
            map.place(new MapObject(Type.LIBRARY, LIBRARY));
        }
        return defended(new WorldState(map.build(), Orders.castles(), Map.of(RUINS, spec)));
    }

    private WorldState defended(WorldState world) {
        var result = world;
        for (int i = 0; i < 12; i++) {
            result = result.troops().add(TYPES.dragon(), Side.BLUE, ENEMY).state();
        }
        return result;
    }

    private Optional<Command> plan(GameState game) {
        var tactics = new Tactics(new DistanceAtlas(game.world().map(), 4), Set.of());
        return tactics.analyze(view(game).inspection()).map(Tactics.Action::command);
    }
}
