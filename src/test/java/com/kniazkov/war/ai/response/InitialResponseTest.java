package com.kniazkov.war.ai.response;

import com.kniazkov.war.core.map.Cell;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.ai.response.ResponseFixtures.ASSAULT;
import static com.kniazkov.war.ai.response.ResponseFixtures.EXPLORE;
import static com.kniazkov.war.ai.response.ResponseFixtures.FIRST;
import static com.kniazkov.war.ai.response.ResponseFixtures.RETREAT;
import static com.kniazkov.war.ai.response.ResponseFixtures.SECOND;
import static com.kniazkov.war.ai.response.ResponseFixtures.THIRD;
import static com.kniazkov.war.ai.response.ResponseFixtures.assault;
import static com.kniazkov.war.ai.response.ResponseFixtures.initial;
import static com.kniazkov.war.ai.response.ResponseFixtures.normalized;
import static com.kniazkov.war.ai.response.ResponseFixtures.option;
import static com.kniazkov.war.ai.response.ResponseFixtures.probability;
import static com.kniazkov.war.ai.response.ResponseFixtures.refusal;
import static com.kniazkov.war.ai.response.ResponseFixtures.scored;
import static com.kniazkov.war.ai.response.ResponseQuery.Mode.COMPLETE;
import static com.kniazkov.war.ai.response.ResponseQuery.Mode.MODEL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P14: точная арифметика, канонизация, отбор и различие невозможного и пропущенного. */
final class InitialResponseTest {
    @Test
    void exampleP142ExpectedDistributionAndDuplicateDoesNotAddAnAnswer() {
        var first = assault("attack", FIRST, 20);
        var duplicate = scored("different-skill", SECOND, ResponseStep.Kind.RETREAT, 10, RETREAT);
        var retreat = scored("retreat", SECOND, ResponseStep.Kind.RETREAT, 10, RETREAT);
        var baseline = refusal(10);
        var result = initial(COMPLETE, first, retreat, baseline, duplicate);
        assertEquals(3, result.options().size());
        assertEquals(Set.of("retreat", "different-skill"), option(result, "retreat").candidate().keys());
        probability(result, "attack", 0.5);
        probability(result, "retreat", 0.25);
        probability(result, "wait", 0.25);
        normalized(result);
        assertEquals(result, initial(COMPLETE, duplicate, baseline, retreat, first));
        assertEquals(1, result.depth());
    }

    @Test
    void commonConstantDoesNotChangeWeightsAndTinyAlternativesSurvive() {
        var first = initial(COMPLETE, refusal(10), assault("attack", FIRST, 20), assault("other", SECOND, 10));
        var shifted = initial(COMPLETE, refusal(1010), assault("attack", FIRST, 1020), assault("other", SECOND, 1010));
        for (var key : List.of("attack", "other", "wait")) {
            assertEquals(option(first, key).initial(), option(shifted, key).initial());
            assertEquals(option(first, key).weight(), option(shifted, key).weight());
        }
        var tiny = initial(COMPLETE, refusal(-20000), assault("attack", FIRST, 20));
        assertTrue(option(tiny, "wait").weight().signum() > 0);
        assertTrue(option(tiny, "wait").probability().signum() > 0);
        assertEquals(0.0, option(tiny, "wait").probability().doubleValue());
        normalized(tiny);
    }

    @Test
    void ordinaryLimitPrefersDifferentTargetsButPreservesRequiredGoalsAndRefusal() {
        var strongest = assault("strongest", FIRST, 100);
        var sameTarget = scored("near", FIRST, ResponseStep.Kind.ATTACK, 99, ASSAULT);
        var diverse = assault("second", SECOND, 90);
        var required = required("rescue", THIRD, 2);
        var worse = required("weak-rescue", THIRD, 1);
        var impossible = impossible("blocked", new Cell(50, 50), 1);
        var result = initial(MODEL, strongest, sameTarget, diverse, required, worse, impossible, refusal(0));
        assertEquals(4, result.included().size());
        assertTrue(result.truncated());
        assertEquals(ResponseOption.Status.OMITTED, option(result, "near").status());
        assertEquals(ResponseOption.Status.OMITTED, option(result, "weak-rescue").status());
        assertEquals(ResponseOption.Status.IMPOSSIBLE, option(result, "blocked").status());
        assertTrue(option(result, "near").score().isPresent());
        assertTrue(option(result, "blocked").score().isEmpty());
        probability(result, "near", 0);
        probability(result, "blocked", 0);
        normalized(result);
        assertEquals(result, initial(MODEL, impossible, worse, diverse, sameTarget, required, refusal(0), strongest));
    }

    @Test
    void repeatedTargetsFillRemainingSpaceAndCompleteControlIsNeverLimited() {
        var attack = assault("attack", FIRST, 50);
        var attackAgain = scored("alternate", FIRST, ResponseStep.Kind.ATTACK, 40, ASSAULT);
        var retreat = scored("retreat", FIRST, ResponseStep.Kind.RETREAT, 30, RETREAT);
        var model = initial(MODEL, refusal(0), attack, attackAgain, retreat);
        assertEquals(3, model.included().size());
        assertEquals(ResponseOption.Status.INCLUDED, option(model, "alternate").status());
        var control = initial(COMPLETE, refusal(0), attack, attackAgain, retreat);
        assertEquals(4, control.included().size());
        assertFalse(control.truncated());
        assertThrows(IllegalArgumentException.class, () -> initial(MODEL, attack));
        assertEquals(1, initial(COMPLETE, attack).included().size());
    }

    @Test
    void equalScoresUseCanonicalGoalsAndEveryMandatoryTargetCanExtendTheModel() {
        var first = assault("first", FIRST, 10);
        var second = assault("second", SECOND, 10);
        var third = assault("third", THIRD, 10);
        var last = required("last", new Cell(42, 10), 0);
        var threat = required("threat", new Cell(43, 10), -1);
        var model = initial(MODEL, threat, third, last, second, first, refusal(0));
        assertEquals(5, model.included().size());
        assertEquals(ResponseOption.Status.INCLUDED, option(model, "first").status());
        assertEquals(ResponseOption.Status.INCLUDED, option(model, "second").status());
        assertEquals(ResponseOption.Status.OMITTED, option(model, "third").status());
        assertEquals(ResponseOption.Status.INCLUDED, option(model, "last").status());
        assertEquals(ResponseOption.Status.INCLUDED, option(model, "threat").status());
        normalized(model);
    }

    @Test
    void contradictoryCanonicalConsequencesAreRejectedRatherThanCountingBoth() {
        assertThrows(IllegalArgumentException.class, () ->
                initial(COMPLETE, assault("one", FIRST, 20), assault("two", FIRST, 21)));
        assertThrows(IllegalArgumentException.class, () ->
                initial(COMPLETE, assault("one", FIRST, 20), assault("one", SECOND, 20)));
        var proposals = new ArrayList<>(List.of(refusal(0), assault("one", FIRST, 10)));
        var query = new ResponseQuery(ResponseFixtures.ACTOR, 50, ResponseFixtures.ACTIVE, proposals, COMPLETE);
        var before = InitialResponsePass.INSTANCE.analyze(query);
        proposals.clear();
        assertEquals(before, InitialResponsePass.INSTANCE.analyze(query));
        assertThrows(UnsupportedOperationException.class, () -> before.options().clear());
    }

    private static ResponseProposal required(String key, Cell target, double z) {
        var plan = ResponseFixtures.plan(ResponseStep.Kind.REINFORCE, target, key);
        return new ResponseProposal(key, plan, new ResponseEvaluation.Scored(z), Set.of(target), Set.of());
    }

    private static ResponseProposal impossible(String key, Cell target, int rule) {
        var plan = ResponseFixtures.plan(ResponseStep.Kind.EXPLORE, target, "");
        return new ResponseProposal(key, plan, new ResponseEvaluation.Impossible("Путь перекрыт " + rule),
                Set.of(target), Set.of(EXPLORE));
    }
}
