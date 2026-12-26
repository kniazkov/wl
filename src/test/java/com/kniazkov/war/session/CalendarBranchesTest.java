package com.kniazkov.war.session;

import com.kniazkov.war.ai.battle.BattlePositionPass;
import com.kniazkov.war.ai.battle.BattlePositionQuery;
import com.kniazkov.war.ai.defense.DefensePass;
import com.kniazkov.war.ai.defense.DefenseQuery;
import com.kniazkov.war.ai.economy.CalendarAction;
import com.kniazkov.war.ai.economy.CalendarEvent;
import com.kniazkov.war.ai.economy.CalendarMoment;
import com.kniazkov.war.ai.economy.CalendarQuery;
import com.kniazkov.war.ai.economy.CalendarStep;
import com.kniazkov.war.ai.economy.ForeignBudget;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.economy.SideEconomy;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.recruitment.KnightOffer;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.CalendarFixtures.A;
import static com.kniazkov.war.session.CalendarFixtures.B;
import static com.kniazkov.war.session.CalendarFixtures.ENEMY;
import static com.kniazkov.war.session.CalendarFixtures.ROUND;
import static com.kniazkov.war.session.CalendarFixtures.action;
import static com.kniazkov.war.session.CalendarFixtures.add;
import static com.kniazkov.war.session.CalendarFixtures.branch;
import static com.kniazkov.war.session.CalendarFixtures.compareState;
import static com.kniazkov.war.session.CalendarFixtures.compareTransition;
import static com.kniazkov.war.session.CalendarFixtures.event;
import static com.kniazkov.war.session.CalendarFixtures.game;
import static com.kniazkov.war.session.CalendarFixtures.graph;
import static com.kniazkov.war.session.CalendarFixtures.report;
import static com.kniazkov.war.session.CalendarFixtures.step;
import static com.kniazkov.war.session.CalendarFixtures.world;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P11.3, реальные составы P10, условная добыча, стоимость найма и налог после захвата. */
final class CalendarBranchesTest {
    private static final Cell FIELD = new Cell(10, 20);
    private static final Cell TARGET = new Cell(11, 20);
    private static final Cell HERO = new Cell(20, 20);
    private static final Cell GUARD = new Cell(21, 20);
    private static final Cell OTHER = new Cell(40, 40);

    @Test
    void p113EightLostCatapultsAndProtectedSurvivingKnightChangeOnlyTheNextPayroll() {
        var cats = add(world(), TYPES.catapult(), 8, FIELD);
        var enemy = cats;
        for (int index = 0; index < 8; index++) {
            enemy = enemy.troops().add(TYPES.dragon(), Side.BLUE, TARGET).state();
        }
        var hero = enemy.troops().add(TYPES.knight(), Side.RED, HERO);
        var guard = hero.state().troops().add(TYPES.dragon(), Side.BLUE, GUARD);
        var initial = game(guard.state().withBonuses(hero.id(), List.of(Bonus.INVULNERABILITY)), 12);
        var graph = graph(initial, Side.RED);
        var ids = initial.world().troops().stackAt(FIELD).orElseThrow().members().stream()
                .map(id -> (FighterRef) new FighterRef.Own(id)).collect(Collectors.toSet());
        var loss = BattlePositionPass.INSTANCE.analyze(new BattlePositionQuery(graph, Side.RED, FIELD, ids,
                TARGET, Optional.empty())).branches().stream().filter(item -> item.casualties().stream()
                .filter(unit -> unit.owner() == Side.RED).count() == 8).findFirst().orElseThrow();
        var save = BattlePositionPass.INSTANCE.analyze(new BattlePositionQuery(graph, Side.RED, HERO,
                Set.of(new FighterRef.Own(hero.id())), GUARD, Optional.empty())).branches().stream()
                .filter(item -> !item.victory() && item.spent().contains(new FighterRef.Own(hero.id())))
                .findFirst().orElseThrow();
        var variant = branch("loss", event("cats", ROUND, new CalendarAction.Battle(TARGET, loss)),
                event("knight", ROUND, new CalendarAction.Battle(GUARD, save)));
        var result = report(initial, 21, variant);
        var outcome = result.branches().getFirst();
        assertEquals(12, action(outcome, "cats").gold());
        assertEquals(12, action(outcome, "knight").gold());
        assertEquals(8, action(outcome, "cats").departed().size());
        assertEquals(8, step(outcome, 21, CalendarStep.Phase.PAYROLL).payment().orElseThrow().required().salaries());
        assertEquals(72, step(result.baseline(), 21, CalendarStep.Phase.PAYROLL)
                .payment().orElseThrow().required().salaries());
        assertEquals(64, step(outcome, 21, CalendarStep.Phase.PAYROLL).gold()
                - step(result.baseline(), 21, CalendarStep.Phase.PAYROLL).gold());
    }

    @Test
    void contingentReceiptCannotFundOtherBranchAndHireIsOnlyPaidOnce() {
        var initial = game(world(), 12);
        var receipt = event("loot", ROUND, new CalendarAction.Receipt(1000, true));
        var offer = new KnightOffer(250, List.of(TYPES.devil()));
        var hire = new CalendarEvent("hire", new CalendarMoment(21, CalendarMoment.Phase.RECRUITMENT, Side.RED),
                new CalendarAction.Hire(A, offer));
        var repeated = new CalendarEvent("hire-again", hire.moment(), hire.action());
        var result = report(initial, 22, branch("without", hire), branch("funded", receipt, hire, hire),
                branch("twice", receipt, hire, repeated));
        var failed = result.branches().getFirst();
        assertEquals("hire", failed.rejected().orElseThrow().event().id());
        assertEquals(82, failed.steps().getLast().gold());
        assertTrue(failed.steps().getLast().army().isEmpty());
        var funded = result.branches().get(1);
        assertEquals(1000, action(funded, "loot").flow().contingent());
        assertEquals(250, action(funded, "hire").flow().expenses());
        assertEquals(2, action(funded, "hire").arrivals().size());
        assertEquals(832, action(funded, "hire").gold());
        assertEquals(0, step(funded, 21, CalendarStep.Phase.PAYROLL).payment().orElseThrow().paid());
        assertEquals(16, step(funded, 22, CalendarStep.Phase.PAYROLL).payment().orElseThrow().paid());
        assertEquals(1, funded.steps().stream().filter(item -> item.event().filter(e -> e.id().equals("hire"))
                .isPresent()).count());
        var twice = result.branches().get(2);
        assertEquals("hire-again", twice.rejected().orElseThrow().event().id());
        assertEquals(832, twice.steps().getLast().gold());
        assertEquals(2, twice.steps().getLast().army().size());
    }

    @Test
    void lossOfNewlyReleasedFighterDoesNotRefundWagesButChangesNextPayment() {
        var initial = game(world().castles().order(Side.RED, A, TYPES.spearman()), 12);
        var id = new com.kniazkov.war.ai.economy.FighterId.Release(21, A);
        var loss = event("lost-new", 21, new CalendarAction.Losses(Set.of(id)));
        var result = report(initial, 22, branch("lost", loss));
        var variant = result.branches().getFirst();
        assertEquals(step(variant, 21, CalendarStep.Phase.PAYROLL).gold(), action(variant, "lost-new").gold());
        assertEquals(1, action(variant, "lost-new").departed().size());
        assertEquals(id, action(variant, "lost-new").departed().getFirst().id());
        assertEquals(1, step(variant, 22, CalendarStep.Phase.PAYROLL).payment().orElseThrow().paid());
        assertEquals(2, step(result.baseline(), 22, CalendarStep.Phase.PAYROLL).payment().orElseThrow().paid());
        var paid = initial.world().castles().finishProduction(20).state().economy()
                .settle(Side.RED, new java.util.Random(35)).state();
        var born = paid.troops().stackAt(A).orElseThrow().members().getFirst();
        var lost = paid.troops().removeCasualty(born, A);
        compareState(lost, action(variant, "lost-new"));
        compareTransition(lost, variant, 22);
    }

    @Test
    void knownTaxIsCreditedOnlyAtFirstPayrollAfterActualCapture() {
        var world = fourCastles(31).withCastleOwner(ENEMY, Side.RED).withCastleOwner(ENEMY, Side.BLUE);
        var foot = world.troops().add(TYPES.spearman(), Side.RED, new Cell(29, 30));
        var initial = game(foot.state(), 12);
        var graph = graph(initial, Side.RED);
        var deadline = DefenseFixtures.deadline(ENEMY, ROUND, Side.RED);
        var defense = new DefenseQuery(graph, Side.BLUE, List.of(deadline), List.of());
        var garrison = DefensePass.INSTANCE.analyze(defense).baseline().garrisons().getFirst();
        var capture = BattlePositionPass.INSTANCE.analyze(new BattlePositionQuery(graph, Side.RED,
                new Cell(29, 30), Set.of(new FighterRef.Own(foot.id())), ENEMY, Optional.of(garrison)))
                .branches().getFirst();
        var forecast = report(initial, 21, branch("capture", event("capture", ROUND,
                new CalendarAction.Battle(ENEMY, capture)))).branches().getFirst();
        var action = action(forecast, "capture");
        assertEquals(12, action.gold());
        assertEquals(101, action.budget().taxes());
        assertFalse(action.estimatedTaxes().contains(ENEMY));
        var tax = step(forecast, 21, CalendarStep.Phase.TAX);
        assertEquals(70, tax.flow().guaranteed());
        assertEquals(31, tax.flow().contingent());
        var actual = Orders.apply(initial, Orders.to(ENEMY, foot.id()));
        compareState(actual.world(), action);
        compareTransition(actual.world(), forecast, 21);
    }

    @Test
    void unknownTaxAndForeignTreasuryOrdersAreExplicitConditionalEstimates() {
        var first = game(fourCastles(31), 12);
        var secondWorld = fourCastles(39).economy().credit(Side.BLUE, 800)
                .castles().order(Side.BLUE, ENEMY, TYPES.catapult());
        var second = game(secondWorld, 12);
        var capture = branch("capture", event("capture", ROUND, new CalendarAction.Capture(ENEMY)));
        var a = report(first, 21, capture);
        var b = report(second, 21, capture);
        assertEquals(a, b);
        var captured = action(a.branches().getFirst(), "capture");
        assertEquals(105, captured.budget().taxes());
        assertTrue(captured.estimatedTaxes().contains(ENEMY));
        var foreign = new ForeignBudget(new SideEconomy(12, false), Map.of(ENEMY,
                new ProductionOrder(TYPES.spearman())));
        var queryA = new CalendarQuery(graph(first, Side.RED), Side.BLUE, 21, List.of(), List.of(),
                Optional.of(foreign));
        var queryB = new CalendarQuery(graph(second, Side.RED), Side.BLUE, 21, List.of(), List.of(),
                Optional.of(foreign));
        assertEquals(report(first, queryA), report(second, queryB));
        assertEquals(70, step(report(first, queryA).baseline(), 21, CalendarStep.Phase.PAYROLL).budget().taxes());
    }

    private static WorldState fourCastles(int enemyTax) {
        var products = List.of(TYPES.spearman(), TYPES.catapult(), TYPES.griffin());
        var spec = new CastleSpec(35, products);
        var foreign = new CastleSpec(enemyTax, products);
        var map = CalendarFixtures.map().place(new MapObject(MapObject.Type.CASTLE, OTHER));
        return new WorldState(map.build(), Map.of(A, CastleState.starting(spec, Side.RED),
                B, CastleState.starting(spec, Side.RED), ENEMY, CastleState.starting(foreign, Side.BLUE),
                OTHER, CastleState.starting(spec, Side.BLUE)));
    }
}
