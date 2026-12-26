package com.kniazkov.war.session;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.BattleOracle.compare;
import static com.kniazkov.war.session.BattleOracle.equal;
import static com.kniazkov.war.session.Orders.FIELD;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ветви после расхода защиты, потери транспорта и выбытия владельца последнего города. */
final class BattleContinuationTest {
    private static final Cell TARGET = new Cell(11, 10);

    @Test
    void captureOfLastCastleEliminatesProtectedDefenderBeforeRetreat() {
        var from = new Cell(27, 28);
        var a = Orders.world().troops().add(TYPES.cavalry(), Side.RED, from);
        var b = a.state().troops().add(TYPES.cavalry(), Side.RED, from);
        var hero = b.state().troops().add(TYPES.knight(), Side.BLUE, Orders.ENEMY);
        var world = hero.state().withBonuses(hero.id(), List.of(Bonus.INVULNERABILITY, Bonus.COMMAND_2));
        var result = compare(world, from, Orders.ENEMY, Set.of(a.id(), b.id()), 2);
        assertTrue(result.summary().victory().signum() > 0);
        result.branches().stream().filter(branch -> branch.outcome().victory()).forEach(branch -> {
            var outcome = branch.outcome();
            assertEquals(Side.BLUE, outcome.eliminated().orElseThrow());
            assertEquals(Side.RED, outcome.owner().orElseThrow());
            assertEquals(0, outcome.walls().orElseThrow());
            assertFalse(outcome.retreats().containsKey(hero.id()));
            assertTrue(outcome.protectedFighters().contains(hero.id()));
            var dead = outcome.casualties().stream().filter(item -> item.unit().id().equals(hero.id()))
                    .findFirst().orElseThrow();
            assertEquals(List.of(Bonus.COMMAND_2), dead.unit().bonuses());
        });
    }

    @Test
    void onWaterLossOfFlightRemovesPassengersWithoutAdditionalDuels() {
        var world = new WorldState(Orders.map().terrain(TARGET, Terrain.WATER).build(), Orders.castles());
        var ship = world.troops().add(TYPES.ship(), Side.BLUE, TARGET);
        var captain = ship.state().troops().add(TYPES.knight(), Side.BLUE, TARGET);
        var wing = captain.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var foot = wing.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        world = foot.state().withBonuses(captain.id(), List.of(Bonus.COMMAND_4, Bonus.COMMAND_4))
                .withBonuses(wing.id(), List.of(Bonus.FLIGHT))
                .withBonuses(foot.id(), List.of(Bonus.MOVEMENT, Bonus.PRODUCTION));
        // Летун держит второго рыцаря до первой потери; отряд теряет обоих в одном поединке.
        var distribution = compare(world, FIELD, TARGET, Set.of(wing.id(), foot.id()), 2);
        assertTrue(distribution.branches().stream().anyMatch(branch ->
                !branch.outcome().victory() && branch.outcome().duels() == 1
                        && branch.outcome().casualties().size() == 2));
    }

    @Test
    void savedAttackerCanDrownAfterItsLastShipIsLostOnShore() {
        var world = new WorldState(Orders.map().terrain(FIELD, Terrain.WATER).build(), Orders.castles());
        var ship = world.troops().add(TYPES.ship(), Side.RED, FIELD);
        var knight = ship.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var dragon = knight.state().troops().add(TYPES.dragon(), Side.BLUE, TARGET);
        world = dragon.state().withBonuses(knight.id(), List.of(Bonus.INVULNERABILITY));
        var result = compare(world, FIELD, TARGET, Set.of(ship.id(), knight.id()), 2);
        assertTrue(result.branches().stream().anyMatch(branch ->
                branch.outcome().protectedFighters().contains(knight.id())
                && branch.outcome().casualties().stream().anyMatch(item -> item.unit().id().equals(knight.id())
                && item.cell().equals(FIELD))));
    }

    @Test
    void twoRetreatingKnightsCannotTakeTheSameLastFreePlace() {
        var map = Orders.map();
        var exit = new Cell(12, 10);
        for (int x = 10; x <= 12; x++) {
            for (int y = 9; y <= 11; y++) {
                var cell = new Cell(x, y);
                if (!Set.of(FIELD, TARGET, exit).contains(cell)) {
                    map.terrain(cell, Terrain.MOUNTAINS);
                }
            }
        }
        var world = new WorldState(map.build(), Orders.castles());
        for (int i = 0; i < 7; i++) {
            world = world.troops().add(TYPES.spearman(), Side.BLUE, exit).state();
        }
        var guard = world.troops().add(TYPES.spearman(), Side.RED, FIELD);
        var warrior = guard.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var one = warrior.state().troops().add(TYPES.knight(), Side.BLUE, TARGET);
        var two = one.state().troops().add(TYPES.knight(), Side.BLUE, TARGET);
        world = two.state().withBonuses(warrior.id(), List.of(Bonus.COMMAND_4, Bonus.COMMAND_4, Bonus.COMMAND_4))
                .withBonuses(one.id(), List.of(Bonus.INVULNERABILITY))
                .withBonuses(two.id(), List.of(Bonus.INVULNERABILITY));
        var result = compare(world, FIELD, TARGET, Set.of(warrior.id()), 2);
        equal("1", result.summary().victory());
        var outcome = result.branches().getFirst().outcome();
        // Второму рыцарю выдали бонус после первого: при равной ценности сохранился
        // порядок, в котором второй уже стоял впереди. Отступает именно он.
        assertEquals(exit, outcome.retreats().get(two.id()));
        assertFalse(outcome.retreats().containsKey(one.id()));
        assertTrue(outcome.casualties().stream().anyMatch(item -> item.unit().id().equals(one.id())));
    }
}
