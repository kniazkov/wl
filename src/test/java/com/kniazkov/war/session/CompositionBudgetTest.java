package com.kniazkov.war.session;

import com.kniazkov.war.ai.composition.ActionBranch;
import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.composition.ActionStatus;
import com.kniazkov.war.ai.composition.BranchBudget;
import com.kniazkov.war.ai.composition.CashEffect;
import com.kniazkov.war.ai.composition.CompositionPass;
import com.kniazkov.war.ai.composition.CompositionQuery;
import com.kniazkov.war.ai.composition.ResponseAction;
import com.kniazkov.war.ai.response.ResponseEvaluation;
import com.kniazkov.war.ai.response.ResponseOutcome;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import com.kniazkov.war.ai.response.ResponseStep;
import com.kniazkov.war.core.side.Side;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CompositionBudgetTest {
    @Test
    void unknownMoneyCannotBeSpentButKnownReceiptFundsTheNextAction() {
        var game = Orders.start(Orders.world());
        var initial = ActionContext.start(StrikeSeriesTest.model(game));
        assertTrue(initial.budget().initial().isEmpty());
        var earn = cash("receipt", 0, 120);
        var pay = cash("expense", 100, 0);
        var result = CompositionPass.INSTANCE.analyze(new CompositionQuery(initial, List.of(earn, pay)));
        assertEquals(ActionStatus.AVAILABLE, result.status());
        assertEquals(20, result.branches().getFirst().context().budget().change());
        var values = (ResponseEvaluation.Outcomes) result.proposal().orElseThrow().evaluation();
        assertEquals(0.2, values.branches().getFirst().change(Side.RED));
        var unknown = CompositionPass.INSTANCE.analyze(new CompositionQuery(initial,
                List.of(pay, earn)));
        assertEquals(ActionStatus.UNKNOWN, unknown.status());
        assertTrue(unknown.proposal().isEmpty());
        assertEquals(0, unknown.branches().getFirst().context().budget().change());
        // Реальная бухгалтерия подтверждает точный денежный результат в этой конкретной ветви.
        var actual = game.world().economy().credit(Side.RED, 120).economy().spend(Side.RED, 100);
        assertEquals(20, actual.economy().of(Side.RED).gold() - game.world().economy().of(Side.RED).gold());
    }

    @Test
    void knownBalanceAndConditionalReceiptAreCheckedBeforeSpending() {
        var position = StrikeSeriesTest.model(Orders.start(Orders.world()));
        var known = new ActionContext(position, new BranchBudget(OptionalLong.of(150), 0), Set.of());
        var pay = cash("expense", 100, 0);
        var blocked = CompositionPass.INSTANCE.analyze(new CompositionQuery(known, List.of(pay, pay)));
        assertEquals(ActionStatus.IMPOSSIBLE, blocked.status());
        assertEquals(-100, blocked.branches().getFirst().context().budget().change());
        ResponseAction conditional = context -> new ActionEvaluation.Available(proposal("coin"),
                List.of(new ActionBranch(context.position(), new BigDecimal("0.5"), Set.of(), new CashEffect(0, 100)),
                        new ActionBranch(context.position(), new BigDecimal("0.5"), Set.of(), CashEffect.NONE)));
        var result = CompositionPass.INSTANCE.analyze(new CompositionQuery(ActionContext.start(position),
                List.of(conditional, pay)));
        assertEquals(ActionStatus.AVAILABLE, result.status());
        assertEquals(2, result.branches().size());
        assertEquals(0, BigDecimal.ONE.compareTo(result.branches().stream().map(branch -> branch.probability())
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
        assertEquals(1, result.branches().stream().filter(branch -> branch.executed().size() == 2).count());
        assertEquals(1, result.branches().stream().filter(branch -> branch.stop()
                == com.kniazkov.war.ai.composition.CompositeBranch.Stop.UNKNOWN).count());
    }

    private static ResponseAction cash(String key, long expense, long receipt) {
        return context -> new ActionEvaluation.Available(proposal(key), List.of(new ActionBranch(context.position(),
                BigDecimal.ONE, Set.of(), new CashEffect(expense, receipt))));
    }

    private static ResponseProposal proposal(String key) {
        var step = new ResponseStep(ResponseStep.Kind.ORDER, Optional.empty(), Orders.HOME, Set.of(), key);
        return new ResponseProposal(key, new ResponsePlan(List.of(step)), new ResponseEvaluation.Outcomes(
                List.of(new ResponseOutcome(BigDecimal.ONE, Map.of(), ResponseOutcome.End.CONTINUES))),
                Set.of(), Set.of());
    }
}
