package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.tactics.Tactics;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.ENEMY;
import static com.kniazkov.war.session.Orders.FIELD;
import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.Strait.view;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Видимый мешок в пределах хода. До остановки рыцаря ценность добычи неизвестна. */
final class BagVisitsTest {
    private static final Cell NEAR = new Cell(11, 10);
    private static final Cell FAR = new Cell(14, 10);

    @Test
    void decidesWithoutKnowingWhichBagContainsFlight() {
        var world = defended(Orders.world());
        var knight = world.troops().add(TYPES.knight(), Side.RED, FIELD);
        for (var item : List.of(Bonus.COMMAND_1, Bonus.FLIGHT)) {
            var other = item == Bonus.FLIGHT ? Bonus.COMMAND_1 : Bonus.FLIGHT;
            var game = Orders.start(leave(leave(knight.state(), NEAR, item), FAR, other));
            assertEquals(BagInspectionView.HIDDEN, view(game).inspection().bag(NEAR));
            assertEquals(Orders.to(NEAR, knight.id()), plan(game).orElseThrow());
        }
    }

    @Test
    void usesNewFlightToCrossWaterInTheSameTurn() {
        var map = Orders.map();
        for (int y = 0; y < 64; y++) {
            map.terrain(new Cell(12, y), Terrain.WATER);
        }
        var world = defended(new WorldState(map.build(), Orders.castles()));
        var knight = world.troops().add(TYPES.knight(), Side.RED, FIELD);
        var game = Orders.start(leave(leave(knight.state(), NEAR, Bonus.FLIGHT), FAR, Bonus.COMMAND_4));
        var ai = new ComputerTurn(new DistanceAtlas(game.world().map(), 4));
        var first = ai.next(view(game));
        assertEquals(Orders.to(NEAR, knight.id()), first);
        var found = Orders.apply(game, first);
        var take = ai.next(view(found));
        assertEquals(BonusCommand.Answer.TAKE_ALL, take);
        var equipped = Orders.apply(found, take);
        var next = ai.next(view(equipped));
        assertEquals(Orders.to(FAR, knight.id()), next);
        var landed = Orders.apply(equipped, next);
        var done = Orders.apply(landed, ai.next(view(landed)));
        assertEquals(List.of(Bonus.FLIGHT, Bonus.COMMAND_4), done.world().unit(knight.id()).orElseThrow().bonuses());
        assertTrue(view(done).inspection().bagCells().isEmpty());
    }

    @Test
    void ignoresDistantBagsAndNeverSendsAnEscortWithoutItsKnight() {
        var world = leave(defended(Orders.world()), new Cell(19, 10), Bonus.FLIGHT);
        var knight = world.troops().add(TYPES.knight(), Side.RED, FIELD);
        assertTrue(plan(Orders.start(knight.state())).isEmpty());
        var guard = leave(world, NEAR, Bonus.COMMAND_4).troops().add(TYPES.archer(), Side.RED, FIELD);
        assertTrue(plan(Orders.start(guard.state())).isEmpty());
    }

    @Test
    void refusesToStopUnderAnImmediateCounterattack() {
        var world = leave(defended(Orders.world()), NEAR, Bonus.FLIGHT);
        var knight = world.troops().add(TYPES.knight(), Side.RED, FIELD);
        assertEquals(Orders.to(NEAR, knight.id()), plan(Orders.start(knight.state())).orElseThrow());
        var hostile = knight.state().troops().add(TYPES.dragon(), Side.BLUE, new Cell(18, 10));
        assertTrue(plan(Orders.start(hostile.state())).isEmpty());
    }

    private WorldState leave(WorldState world, Cell site, Bonus item) {
        var knight = world.troops().add(TYPES.knight(), Side.BLUE, site);
        return knight.state().withBonuses(knight.id(), List.of(item)).removeUnit(knight.id());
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
