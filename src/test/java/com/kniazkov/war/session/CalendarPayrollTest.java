package com.kniazkov.war.session;

import com.kniazkov.war.ai.economy.CalendarAction;
import com.kniazkov.war.ai.economy.CalendarStep;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.turn.GameState;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.CalendarFixtures.A;
import static com.kniazkov.war.session.CalendarFixtures.B;
import static com.kniazkov.war.session.CalendarFixtures.ROUND;
import static com.kniazkov.war.session.CalendarFixtures.action;
import static com.kniazkov.war.session.CalendarFixtures.add;
import static com.kniazkov.war.session.CalendarFixtures.branch;
import static com.kniazkov.war.session.CalendarFixtures.compareState;
import static com.kniazkov.war.session.CalendarFixtures.compareTransition;
import static com.kniazkov.war.session.CalendarFixtures.event;
import static com.kniazkov.war.session.CalendarFixtures.game;
import static com.kniazkov.war.session.CalendarFixtures.known;
import static com.kniazkov.war.session.CalendarFixtures.report;
import static com.kniazkov.war.session.CalendarFixtures.step;
import static com.kniazkov.war.session.CalendarFixtures.world;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P11.1, P11.2, P11.4 и точные границы выплаты. */
final class CalendarPayrollTest {
    @Test
    void p111TwoSpearmenPerRoundConsumeTheReserveAndStoppingBothKeepsTwelve() {
        var troops = add(world(), TYPES.griffin(), 7, A);
        var ordered = troops.castles().order(Side.RED, A, TYPES.spearman())
                .castles().order(Side.RED, B, TYPES.spearman());
        var initial = game(ordered, 12);
        var stop = branch("Остановить", event("stop-a", ROUND, new CalendarAction.Order(A, Optional.empty())),
                event("stop-b", ROUND, new CalendarAction.Order(B, Optional.empty())));
        var report = report(initial, 24, stop);
        var baseline = report.baseline();
        var actual = initial.world();
        var expected = List.of(10L, 6L, 0L, 0L);
        for (int round = 21; round <= 24; round++) {
            var payout = step(baseline, round, CalendarStep.Phase.PAYROLL);
            assertEquals(70 + 2L * (round - ROUND), payout.payment().orElseThrow().required().salaries());
            assertEquals(expected.get(round - 21).longValue(), payout.gold());
            assertEquals(12, step(report.branches().getFirst(), round, CalendarStep.Phase.PAYROLL).gold());
            actual = compareTransition(actual, baseline, round);
        }
        assertEquals(24, baseline.firstShortage().orElseThrow().round());
        assertEquals(8, baseline.firstShortage().orElseThrow().missing());
        assertEquals(8, step(baseline, 24, CalendarStep.Phase.PRODUCTION).army().size()
                - step(report.branches().getFirst(), 24, CalendarStep.Phase.PRODUCTION).army().size());
        assertTrue(step(baseline, 24, CalendarStep.Phase.PAYROLL).productionBlocked());
        assertTrue(report.branches().getFirst().firstShortage().isEmpty());
        // Ещё две полные фактические смены раунда через EndTurn, а не только вызовы расчёта.
        var next = AssaultFixtures.nextRound(initial);
        compareState(next.world(), step(baseline, 21, CalendarStep.Phase.PAYROLL));
        compareState(AssaultFixtures.nextRound(next).world(), step(baseline, 22, CalendarStep.Phase.PAYROLL));
    }

    @Test
    void p112BlockedReleaseStopsOrderWithoutCreatingSalary() {
        var map = CalendarFixtures.map();
        for (int x = 0; x < 64; x++) {
            for (int y = 0; y < 64; y++) {
                var cell = new Cell(x, y);
                map.terrain(cell, mapCell(cell) ? Terrain.PLAIN : Terrain.MOUNTAINS);
            }
        }
        var troops = add(world(map), TYPES.spearman(), 32, A);
        var initial = game(troops.castles().order(Side.RED, A, TYPES.spearman()), 12);
        var forecast = report(initial, 21).baseline();
        var production = step(forecast, 21, CalendarStep.Phase.PRODUCTION);
        assertTrue(production.releases().getFirst().blocked());
        assertEquals(32, production.army().size());
        assertEquals(32, production.budget().salaries());
        assertTrue(production.arrivals().isEmpty());
        assertTrue(production.towns().stream().allMatch(town -> town.order().isEmpty()));
        compareTransition(initial.world(), forecast, 21);
    }

    @Test
    void balanceMinusOneZeroPlusOneMatchesKernelAndOnlyShortageStopsOrders() {
        for (int count = 1; count <= 3; count++) {
            var troops = add(add(world(), TYPES.griffin(), 6, A), TYPES.catapult(), 1, B);
            var initial = game(add(troops, TYPES.spearman(), count, B), 0);
            var result = report(initial, 21).baseline();
            var paid = step(result, 21, CalendarStep.Phase.PAYROLL);
            assertEquals(Math.max(0, 2 - count), paid.gold());
            assertEquals(count == 3, paid.productionBlocked());
            assertEquals(count == 3, result.firstShortage().isPresent());
            compareTransition(initial.world(), result, 21);
        }
    }

    @Test
    void p114DismissalUnlocksAllOrdersAndRepeatedSelectionPreservesProgress() {
        var initial = blocked();
        var foot = initial.world().troops().stackAt(B).orElseThrow().members().stream()
                .filter(id -> initial.world().unit(id).orElseThrow().type() == TYPES.spearman())
                .findFirst().orElseThrow();
        var dismiss = event("dismiss", ROUND, new CalendarAction.Dismiss(Set.of(known(foot))));
        var order = event("order", ROUND, new CalendarAction.Order(A, Optional.of(TYPES.spearman())));
        var repeat = event("repeat", 21, new CalendarAction.Order(A, Optional.of(TYPES.spearman())));
        var unlock = branch("unlock", dismiss, order, order, repeat);
        var blocked = branch("blocked", order);
        var result = report(initial, 21, blocked, unlock);
        assertTrue(result.branches().getFirst().rejected().isPresent());
        var forecast = result.branches().get(1);
        assertFalse(action(forecast, "dismiss").productionBlocked());
        assertEquals(1, action(forecast, "dismiss").budget().balance());
        assertEquals(0, action(forecast, "order").nextPayroll().orElseThrow().budget().balance());
        assertFalse(action(forecast, "order").productionBlocked());
        assertEquals(0, action(forecast, "repeat").flow().expenses());
        var reduced = Orders.apply(initial, new FieldCommand.Dismiss(Set.of(foot)));
        var selected = Orders.apply(reduced, new CastleCommand.Production(A, Optional.of(TYPES.spearman()), true));
        compareState(selected.world(), action(forecast, "order"));
        var next = AssaultFixtures.nextRound(selected);
        compareState(next.world(), action(forecast, "repeat"));
        var reloaded = GameState.restore(next.world().map(), next.snapshot());
        assertFalse(reloaded.world().economy().of(Side.RED).productionBlocked());
        assertTrue(Orders.apply(reloaded, new CastleCommand.Production(B, Optional.of(TYPES.spearman()), true))
                .world().castles().at(B).order().isPresent());
    }

    @Test
    void firstCoinUnlocksEvenWhenCurrentBudgetRemainsNegative() {
        var initial = blocked();
        var extra = initial.world().troops().add(TYPES.catapult(), Side.RED, A);
        var game = DefenseFixtures.at(initial, extra.state(), ROUND, Side.RED);
        var receipt = event("coin", ROUND, new CalendarAction.Receipt(1, true));
        var forecast = report(game, ROUND, branch("coin", receipt)).branches().getFirst();
        var credited = action(forecast, "coin");
        assertEquals(-8, credited.budget().balance());
        assertEquals(1, credited.gold());
        assertFalse(credited.productionBlocked());
        assertEquals(1, credited.flow().contingent());
        compareState(game.world().economy().credit(Side.RED, 1), credited);
    }

    private static GameState blocked() {
        var troops = add(add(world(), TYPES.griffin(), 6, A), TYPES.catapult(), 1, B);
        var initial = game(add(troops, TYPES.spearman(), 3, B), 0);
        var unpaid = initial.world().economy().settle(Side.RED, new Random(12)).state();
        assertTrue(unpaid.economy().of(Side.RED).productionBlocked());
        return DefenseFixtures.at(initial, unpaid, ROUND, Side.RED);
    }

    private static boolean mapCell(Cell cell) {
        return List.of(A, B, CalendarFixtures.ENEMY).stream().anyMatch(castle -> cell.x() >= castle.x()
                && cell.x() < castle.x() + 2 && cell.y() >= castle.y() && cell.y() < castle.y() + 2);
    }
}
