package com.kniazkov.war.session;

import com.kniazkov.war.ai.economy.CalendarAction;
import com.kniazkov.war.ai.economy.CalendarBranch;
import com.kniazkov.war.ai.economy.CalendarQuery;
import com.kniazkov.war.ai.economy.CalendarStep;
import com.kniazkov.war.ai.economy.FighterId;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.economy.PayrollLoss;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.CalendarFixtures.A;
import static com.kniazkov.war.session.CalendarFixtures.ROUND;
import static com.kniazkov.war.session.CalendarFixtures.action;
import static com.kniazkov.war.session.CalendarFixtures.branch;
import static com.kniazkov.war.session.CalendarFixtures.compareState;
import static com.kniazkov.war.session.CalendarFixtures.event;
import static com.kniazkov.war.session.CalendarFixtures.game;
import static com.kniazkov.war.session.CalendarFixtures.graph;
import static com.kniazkov.war.session.CalendarFixtures.known;
import static com.kniazkov.war.session.CalendarFixtures.report;
import static com.kniazkov.war.session.CalendarFixtures.step;
import static com.kniazkov.war.session.CalendarFixtures.world;
import static com.kniazkov.war.session.Orders.FIELD;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Уже завершённые фазы не повторяются, обязательные траты и конкретные дезертиры учитываются точно. */
final class CalendarPhaseTest {
    @Test
    void snapshotBeforePayrollDoesNotRepeatProductionOrSkipCurrentPayment() {
        var foot = world().troops().add(TYPES.spearman(), Side.RED, A);
        var initial = GameState.start(foot.state(), Side.RED, 17);
        var query = new CalendarQuery(graph(initial, Side.RED), Side.RED, 1, List.of(), List.of(), Optional.empty());
        var calendar = report(initial, query).baseline();
        assertEquals(1, calendar.steps().getFirst().nextPayroll().orElseThrow().round());
        assertTrue(calendar.steps().stream().noneMatch(item -> item.phase() == CalendarStep.Phase.PRODUCTION));
        compareState(initial.settle(Side.RED).world(), step(calendar, 1, CalendarStep.Phase.PAYROLL));
    }

    @Test
    void repeatedLongOrderKeepsProgressAndCommonExpenseIsPaidOnceInBothVariants() {
        var initial = game(world().castles().order(Side.RED, A, TYPES.catapult()), 12);
        var expense = event("required", ROUND, new CalendarAction.Expense(5));
        var repeat = event("same", 21, new CalendarAction.Order(A, Optional.of(TYPES.catapult())));
        var query = new CalendarQuery(graph(initial, Side.RED), Side.RED, 21, List.of(expense),
                List.of(branch("same", expense, repeat)), Optional.empty());
        var report = report(initial, query);
        var baseline = report.baseline();
        var variant = report.branches().getFirst();
        assertEquals(7, action(baseline, "required").gold());
        assertEquals(7, action(variant, "required").gold());
        assertEquals(1, action(variant, "same").towns().getFirst().order().orElseThrow().spentRounds());
        assertEquals(0, action(variant, "same").flow().expenses());
        assertEquals(step(baseline, 21, CalendarStep.Phase.PAYROLL).gold(), action(variant, "same").gold());
    }

    @Test
    void prescribedDeserterWithFlightAndWithoutFlightMatchBothActualPayrollBranches() {
        var map = Orders.map().terrain(FIELD, Terrain.WATER).build();
        var ship = new WorldState(map, Orders.castles()).troops().add(TYPES.ship(), Side.RED, FIELD);
        var carrier = ship.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var passenger = carrier.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var world = passenger.state();
        for (int index = 0; index < 3; index++) {
            world = world.troops().add(TYPES.knight(), Side.RED, FIELD).state();
        }
        world = world.withBonuses(carrier.id(), List.of(Bonus.FLIGHT)).troops().removeCasualty(ship.id(), FIELD);
        var initial = game(world, 0);
        var first = new CalendarBranch("carrier", List.of(), Map.of(21, List.of(known(carrier.id()))));
        var second = new CalendarBranch("passenger", List.of(), Map.of(21, List.of(known(passenger.id()))));
        var forecast = report(initial, 21, first, second);
        var fell = step(forecast.branches().getFirst(), 21, CalendarStep.Phase.PAYROLL);
        var saved = step(forecast.branches().get(1), 21, CalendarStep.Phase.PAYROLL);
        assertEquals(5, fell.payment().orElseThrow().losses().size());
        assertEquals(4, fell.payment().orElseThrow().losses().stream()
                .filter(loss -> loss.cause() == PayrollLoss.Cause.FALL).count());
        assertEquals(35, fell.payment().orElseThrow().forfeited());
        assertEquals(1, saved.payment().orElseThrow().losses().size());
        assertEquals(32, saved.payment().orElseThrow().paid());
        assertEquals(3, saved.payment().orElseThrow().forfeited());
        assertFalse(saved.productionBlocked());
        compareChoice(initial.world(), carrier.id(), fell);
        compareChoice(initial.world(), passenger.id(), saved);
        assertTrue(forecast.baseline().assumptions().stream().anyMatch(message -> message.contains("дезертир")));
    }

    @Test
    void productionBonusAppliesOnlyAtNewOrderAndRepeatedReleaseMatchesActualPlacement() {
        var knight = world().troops().add(TYPES.knight(), Side.RED, A);
        var prepared = knight.state().withBonuses(knight.id(), List.of(Bonus.PRODUCTION, Bonus.PRODUCTION))
                .castles().order(Side.RED, A, TYPES.catapult());
        var initial = game(prepared, 12);
        var result = report(initial, 25).baseline();
        assertEquals(1, step(result, 21, CalendarStep.Phase.PRODUCTION)
                .towns().getFirst().order().orElseThrow().remainingRounds());
        assertEquals(1, step(result, 22, CalendarStep.Phase.PRODUCTION).arrivals().size());
        assertEquals(1, step(result, 24, CalendarStep.Phase.PRODUCTION).arrivals().size());
        var state = initial.world();
        for (int round = 21; round <= 25; round++) {
            state = CalendarFixtures.compareTransition(state, result, round);
        }
    }

    @Test
    void concreteRuinsRewardIsConditionalAndCannotBeReceivedTwice() {
        var site = new Cell(10, 20);
        var map = CalendarFixtures.map().place(new MapObject(MapObject.Type.RUINS, site));
        var seed = world(CalendarFixtures.map());
        var towns = Map.of(A, seed.castles().at(A), CalendarFixtures.B, seed.castles().at(CalendarFixtures.B),
                CalendarFixtures.ENEMY, seed.castles().at(CalendarFixtures.ENEMY));
        var reward = new GoldReward(1200);
        var knight = new WorldState(map.build(), towns, Map.of(site, new RuinsSpec(TYPES.wizard(), reward)))
                .troops().add(TYPES.knight(), Side.RED, new Cell(9, 20));
        var initial = game(knight.state(), 12);
        var loot = event("ruin-one", ROUND, new CalendarAction.Loot(site, known(knight.id()), reward));
        var doubleLoot = event("ruin-two", ROUND, new CalendarAction.Loot(site, known(knight.id()), reward));
        var result = report(initial, ROUND, branch("loot", loot, doubleLoot));
        var variant = result.branches().getFirst();
        assertEquals(12, result.baseline().steps().getFirst().gold());
        assertEquals(1212, action(variant, "ruin-one").gold());
        assertEquals(1200, action(variant, "ruin-one").flow().contingent());
        assertEquals("ruin-two", variant.rejected().orElseThrow().event().id());
        assertEquals(1212, variant.steps().getLast().gold());
    }

    private static void compareChoice(WorldState world, UnitId id, CalendarStep forecast) {
        var members = world.troops().stackAt(FIELD).orElseThrow().members();
        var paid = world.economy().settle(Side.RED, new Choice(members.indexOf(id)));
        compareState(paid.state(), forecast);
        var expected = forecast.payment().orElseThrow().losses();
        assertEquals(paid.losses().stream().map(PayrollLoss::id).toList(), expected.stream()
                .map(loss -> ((FighterRef.Own) ((FighterId.Known) loss.fighter().id()).reference()).id()).toList());
        assertEquals(paid.losses().stream().map(PayrollLoss::cause).toList(), expected.stream()
                .map(loss -> loss.cause()).toList());
    }

    private record Choice(int index) implements RandomGenerator {
        @Override
        public long nextLong() {
            throw new AssertionError("Нужен только выбор дезертира");
        }

        @Override
        public int nextInt(int bound) {
            assertTrue(index >= 0 && index < bound);
            return index;
        }
    }
}
