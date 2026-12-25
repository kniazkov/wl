package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.tactics.Tactics;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.production.Fortification;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.kniazkov.war.session.Orders.ENEMY;
import static com.kniazkov.war.session.Orders.HOME;
import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.Strait.view;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Решения компьютера об укреплениях, подходе войск и расходах на несколько замков. */
final class FortificationTest {
    private static final Cell NEAR = new Cell(10, 3);
    private static final Cell FAR = new Cell(16, 3);
    private static final Cell OTHER = new Cell(50, 5);
    private static final CastleCommand.Upgrade UPGRADE = new CastleCommand.Upgrade(HOME);

    @Test
    void paysExactlyOnceEvenWhenResumedInTheSameTurn(@TempDir Path root) throws IOException {
        var game = funds(siege(1, NEAR), 40);
        assertTrue(plan(funds(game, 39)).isEmpty());
        assertEquals(UPGRADE, plan(game).orElseThrow());
        var paid = Orders.apply(game, UPGRADE);
        assertEquals(0, view(paid).inspection().gold());
        var funded = paid.world().economy().credit(Side.RED, 1000);
        var current = paid.pickups().afterEvent(Side.RED, funded, List.of());
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            long number = games.create(current);
            try (var session = games.open(number, SaveFailure::exit)) {
                var restored = session.current().game();
                var walls = view(restored).inspection().ownCastle(HOME).orElseThrow().walls();
                assertEquals(new Fortification(2, 1), walls);
                assertTrue(walls.upgradeCost(1).isEmpty());
                assertTrue(plan(restored).isEmpty());
            }
        }
    }

    @Test
    void startsTwoPurchasesEvenWhenTheFirstAloneHasNoEffect() {
        assertTrue(plan(siege(4, NEAR)).isEmpty());
        var game = funds(siege(4, FAR), 220);
        assertEquals(220, new Fortification(4, 0).costTo(6));
        assertEquals(UPGRADE, plan(game).orElseThrow());
        var first = Orders.apply(game, UPGRADE);
        assertEquals(120, view(first).inspection().gold());
        var turn = Orders.apply(first, EndTurn.INSTANCE);
        var rider = turn.world().snapshot().deployment().at(FAR).orElseThrow().members().getFirst();
        var approaching = Orders.apply(turn, Side.BLUE, Orders.to(NEAR, rider));
        var second = Orders.advance(Orders.apply(approaching, Side.BLUE, EndTurn.INSTANCE));
        assertEquals(UPGRADE, plan(second).orElseThrow());
        var finalState = Orders.apply(second, UPGRADE);
        assertEquals(6, finalState.world().castles().at(HOME).fortification());
    }

    @Test
    void accountsForNextIncomeWithoutSpendingItNow() {
        // Доход 35 минус жалование 3. Вторые 120 можно внести после следующей выплаты.
        var game = siege(4, FAR);
        assertEquals(UPGRADE, plan(funds(game, 188)).orElseThrow());
        assertTrue(plan(funds(game, 187)).isEmpty());
        assertTrue(plan(funds(game, 99)).isEmpty());
    }

    @Test
    void avoidsBuildingForAnEmptySafeOrFullyImprovedCastle() {
        assertTrue(plan(Orders.start(home(1).troops().add(TYPES.cavalry(), Side.BLUE, NEAR).state())).isEmpty());
        assertTrue(new Fortification(9, 8).upgradeCost(9).isEmpty());
        assertTrue(plan(siege(1, new Cell(31, 3))).isEmpty());
    }

    @Test
    void distinguishesOneHundredGoldFromNinetyNine() {
        var guard = add(home(4), TYPES.archer(), Side.RED, HOME);
        var game = Orders.start(add(guard, TYPES.cavalry(), Side.BLUE, NEAR));
        assertTrue(plan(funds(game, 99)).isEmpty());
        assertEquals(UPGRADE, plan(funds(game, 100)).orElseThrow());
    }

    @Test
    void reservesPayForTheTroopsAlreadyInServiceAndTheNextTwoReleases() {
        var world = add(home(1), TYPES.heavyInfantry(), Side.RED, HOME);
        var first = world.troops().add(TYPES.dragon(), Side.RED, OTHER);
        var second = first.state().troops().add(TYPES.dragon(), Side.RED, OTHER);
        var game = Orders.start(add(second.state(), TYPES.cavalry(), Side.BLUE, NEAR));
        var order = new CastleCommand.Production(HOME, Optional.of(TYPES.spearman()), false);
        var ready = Orders.apply(game, order);
        // Было 35 - 43. С выпуском двух копейщиков следующие выплаты сократят казну на 9 и 10.
        var busy = Set.of(first.id(), second.id());
        assertTrue(plan(funds(ready, 58), busy).isEmpty());
        assertEquals(UPGRADE, plan(funds(ready, 59), busy).orElseThrow());
    }

    @Test
    void protectsTheNextOpportunityToHireAKnight() {
        var game = siege(1, NEAR);
        for (int i = 1; i < 4; i++) {
            var other = Orders.apply(game, EndTurn.INSTANCE);
            game = Orders.advance(Orders.apply(other, Side.BLUE, EndTurn.INSTANCE));
        }
        // После выплаты будет 289 либо 290. На покупку нужно 40, на минимальный наём ещё 250.
        assertTrue(plan(funds(game, 257)).isEmpty());
        assertEquals(UPGRADE, plan(funds(game, 258)).orElseThrow());
    }

    @Test
    void sendsTroopsBeforePayingForTheWalls() {
        var defender = home(1).troops().add(TYPES.cavalry(), Side.BLUE, NEAR);
        var helper = defender.state().troops().add(TYPES.heavyInfantry(), Side.RED, new Cell(5, 5));
        var game = Orders.start(helper.state());
        var aid = assertInstanceOf(FieldCommand.MoveTo.class, plan(game).orElseThrow());
        assertEquals(Orders.to(HOME, helper.id()), aid);
        var protectedTown = Orders.apply(game, aid);
        assertEquals(UPGRADE, plan(protectedTown).orElseThrow());
    }

    @Test
    void spendsTheSharedTreasuryOnlyOnTheBetterDefense() {
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, OTHER));
        var towns = new HashMap<>(Orders.castles());
        towns.put(OTHER, CastleState.starting(towns.get(HOME).spec(), Side.RED));
        var state = new WorldState(map.build(), towns);
        state = add(state, TYPES.archer(), Side.RED, HOME);
        state = add(state, TYPES.heavyInfantry(), Side.RED, OTHER);
        state = add(state, TYPES.cavalry(), Side.BLUE, NEAR);
        state = add(state, TYPES.cavalry(), Side.BLUE, new Cell(45, 5));
        var game = funds(Orders.start(state), 40);
        var order = plan(game).orElseThrow();
        assertEquals(new CastleCommand.Upgrade(OTHER), order);
        assertTrue(plan(Orders.apply(game, order)).isEmpty());
    }

    @Test
    void computerActuallyBuildsAfterPlacingAnOrder() {
        var game = siege(1, NEAR);
        var computer = new ComputerTurn(new DistanceAtlas(game.world().map(), 4));
        var opening = assertInstanceOf(CastleCommand.Production.class, computer.next(view(game)));
        var ordered = Orders.apply(game, opening);
        assertEquals(UPGRADE, computer.next(view(ordered)));
        assertEquals(EndTurn.INSTANCE, computer.next(view(Orders.apply(ordered, UPGRADE))));
    }

    private Optional<Command> plan(GameState game) {
        return plan(game, Set.of());
    }

    private Optional<Command> plan(GameState game, Set<UnitId> busy) {
        var player = new PositionGraph(view(game));
        var tactics = new Tactics(new DistanceAtlas(game.world().map(), 4), busy, player);
        return tactics.analyze(player.facts()).map(Tactics.Action::command);
    }

    private GameState funds(GameState game, long gold) {
        var changed = game.world().economy().spend(Side.RED, view(game).inspection().gold() - gold);
        return game.pickups().afterEvent(Side.RED, changed, List.of());
    }

    private GameState siege(int level, Cell from) {
        var guard = add(home(level), TYPES.heavyInfantry(), Side.RED, HOME);
        return Orders.start(add(guard, TYPES.cavalry(), Side.BLUE, from));
    }

    private WorldState home(int level) {
        var towns = new HashMap<>(Orders.castles());
        if (level != 1) {
            towns.put(HOME, CastleState.neutral(towns.get(HOME).spec(), level + 1));
        }
        var world = new WorldState(Orders.map().build(), towns);
        if (level != 1) {
            world = world.withCastleOwner(HOME, Side.RED);
        }
        for (int i = 0; i < 8; i++) {
            world = add(world, TYPES.spearman(), Side.BLUE, ENEMY);
        }
        return world;
    }

    private WorldState add(WorldState world, UnitType type, Side side, Cell cell) {
        return world.troops().add(type, side, cell).state();
    }
}
