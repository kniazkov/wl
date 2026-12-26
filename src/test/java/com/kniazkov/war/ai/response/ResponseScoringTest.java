package com.kniazkov.war.ai.response;

import com.kniazkov.war.core.side.Side;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.ai.response.ResponseFixtures.ACTIVE;
import static com.kniazkov.war.ai.response.ResponseFixtures.ACTOR;
import static com.kniazkov.war.ai.response.ResponseFixtures.FIRST;
import static com.kniazkov.war.ai.response.ResponseFixtures.SECOND;
import static com.kniazkov.war.ai.response.ResponseFixtures.THIRD;
import static com.kniazkov.war.ai.response.ResponseFixtures.option;
import static com.kniazkov.war.ai.response.ResponseFixtures.plan;
import static com.kniazkov.war.ai.response.ResponseQuery.Mode.COMPLETE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Проверяет g, x, M, R и общую базу P14 по формулам ТЗ. */
final class ResponseScoringTest {
    @Test
    void commonBaselinePreservesItsRiskAndReinforcementUsesTheSameBase() {
        var baseline = proposal("wait", ResponsePlan.NONE, branch("0.8", -10, 10), branch("0.2", 0, 0));
        var rescue = proposal("save", plan(ResponseStep.Kind.REINFORCE, FIRST, ""), branch("0.2", -15, 10),
                branch("0.8", 0, 0));
        var forecast = score(45, baseline, rescue);
        assertEquals(new ResponseScore(0, 3.2), option(forecast, "wait").score().orElseThrow());
        assertEquals(new ResponseScore(11, 4), option(forecast, "save").score().orElseThrow());
        assertEquals(9, option(forecast, "save").score().orElseThrow().value());
    }

    @Test
    void continuingOutcomesSaturateButVictoryAndDefeatIgnoreMaterialChanges() {
        var wait = proposal("wait", ResponsePlan.NONE, branch("1", 0, 0));
        var profit = proposal("profit", plan(ResponseStep.Kind.ASSAULT, FIRST, ""), branch("1", 100, 0));
        var loss = proposal("loss", plan(ResponseStep.Kind.ASSAULT, SECOND, ""), branch("1", 0, 100));
        var costlyWin = proposal("win", plan(ResponseStep.Kind.ASSAULT, THIRD, ""),
                new ResponseOutcome(BigDecimal.ONE, Map.of(Side.RED, -500.0), ResponseOutcome.End.WINS));
        var outcome = score(45, wait, profit, loss, costlyWin);
        assertEquals(75, option(outcome, "profit").score().orElseThrow().value());
        assertEquals(-75, option(outcome, "loss").score().orElseThrow().value());
        assertEquals(100, option(outcome, "win").score().orElseThrow().value());
        var risky = proposal("risky", plan(ResponseStep.Kind.ATTACK, THIRD, ""),
                new ResponseOutcome(new BigDecimal("0.5"), Map.of(), ResponseOutcome.End.WINS),
                new ResponseOutcome(new BigDecimal("0.5"), Map.of(), ResponseOutcome.End.LOSES));
        var large = score(200, wait, risky);
        assertEquals(new ResponseScore(0, 200), option(large, "risky").score().orElseThrow());
        assertEquals(-100, option(large, "risky").score().orElseThrow().value());
    }

    @Test
    void equivalentSplitBranchesAndZeroFieldsDoNotDuplicateActions() {
        var wait = proposal("wait", ResponsePlan.NONE, branch("1", 0, 0));
        var attack = plan(ResponseStep.Kind.ASSAULT, FIRST, "");
        var primary = proposal("whole", attack, branch("1", 20, 0));
        var duplicate = proposal("split", attack, branch("0.5", 20, 0),
                new ResponseOutcome(new BigDecimal("0.5"), Map.of(Side.RED, 20.0, Side.ORANGE, 0.0),
                        ResponseOutcome.End.CONTINUES));
        var forecast = score(50, wait, primary, duplicate);
        assertEquals(2, forecast.options().size());
        assertEquals(Set.of("whole", "split"), option(forecast, "whole").candidate().keys());
        assertEquals(20, option(forecast, "whole").score().orElseThrow().value());
        assertEquals(forecast, score(50, duplicate, primary, wait));
    }

    @Test
    void allOpponentsContributeAndMissingOrInvalidBaselineIsRejected() {
        var wait = proposal("wait", ResponsePlan.NONE, branch("1", 0, 0));
        var attack = proposal("attack", plan(ResponseStep.Kind.ASSAULT, FIRST, ""),
                new ResponseOutcome(BigDecimal.ONE, Map.of(Side.RED, 5.0, Side.BLUE, -10.0, Side.ORANGE, 3.0),
                        ResponseOutcome.End.CONTINUES));
        assertEquals(12, option(score(45, wait, attack), "attack").score().orElseThrow().value());
        assertThrows(IllegalArgumentException.class, () -> score(45, attack));
        assertThrows(IllegalArgumentException.class, () -> score(45, ResponseFixtures.refusal(0), attack));
        assertThrows(IllegalArgumentException.class, () -> new ResponseEvaluation.Outcomes(List.of(
                branch("0.1", 0, 0))));
    }

    private static ResponseProposal proposal(String key, ResponsePlan plan, ResponseOutcome... outcomes) {
        return new ResponseProposal(key, plan, new ResponseEvaluation.Outcomes(List.of(outcomes)), Set.of(), Set.of());
    }

    private static ResponseOutcome branch(String probability, double red, double blue) {
        return new ResponseOutcome(new BigDecimal(probability), Map.of(Side.RED, red, Side.BLUE, blue),
                ResponseOutcome.End.CONTINUES);
    }

    private static ResponseForecast score(double strength, ResponseProposal... proposals) {
        return InitialResponsePass.INSTANCE.analyze(new ResponseQuery(ACTOR, strength, ACTIVE,
                List.of(proposals), COMPLETE));
    }
}
