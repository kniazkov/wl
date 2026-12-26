package com.kniazkov.war.ai.response;

import com.kniazkov.war.ai.habit.HabitWeights;
import com.kniazkov.war.core.side.Side;
import java.math.BigDecimal;
import java.util.Map;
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
import static org.junit.jupiter.api.Assertions.assertEquals;

/** P15: сохраняет начальное распределение и распределяет именно наблюдавшийся вес. */
final class HabitResponseTest {
    @Test
    void exampleP151UsesFourFreshAssaultsAndDoesNotApplyThemTwice() {
        var base = initial(COMPLETE, refusal(0), assault("attack", FIRST, 0));
        var weights = new HabitWeights(Map.of(pattern(Side.RED, ASSAULT), 4.0));
        var result = refine(base, weights);
        probability(result, "attack", 0.75);
        probability(result, "wait", 0.25);
        assertEquals(result, refine(result, weights));
        assertEquals(base, refine(base, new HabitWeights(Map.of(pattern(Side.ORANGE, ASSAULT), 4.0))));
        assertEquals(base, refine(base, new HabitWeights(Map.of())));
        assertEquals(0.5, option(result, "attack").initial().doubleValue());
        normalized(result);
    }

    @Test
    void threeAnswersAndBlockedRouteExcludeTheOldWeightFromDenominator() {
        var attack = assault("attack", FIRST, 20);
        var retreat = scored("retreat", SECOND, ResponseStep.Kind.RETREAT, 10, RETREAT);
        var ruins = scored("ruins", THIRD, ResponseStep.Kind.EXPLORE, 10, EXPLORE);
        var weights = new HabitWeights(Map.of(pattern(Side.RED, ASSAULT), 2.0,
                pattern(Side.RED, EXPLORE), 2.0, pattern(Side.ORANGE, RETREAT), 500.0));
        var result = refine(initial(COMPLETE, attack, retreat, ruins), weights);
        probability(result, "attack", 0.5);
        probability(result, "retreat", 0.125);
        probability(result, "ruins", 0.375);
        var blocked = new ResponseProposal("ruins", ruins.plan(),
                new ResponseEvaluation.Impossible("Нет доступного пути"), Set.of(), ruins.habits());
        var equal = assault("attack", FIRST, 10);
        var revised = refine(initial(COMPLETE, blocked, retreat, equal), weights);
        probability(revised, "attack", 2.0 / 3);
        probability(revised, "retreat", 1.0 / 3);
        probability(revised, "ruins", 0);
        normalized(revised);
    }

    @Test
    void severalTargetsShareOneObservedWeightInProportionToInitialProbabilities() {
        var first = assault("first", FIRST, 10);
        var second = assault("second", SECOND, 0);
        var base = initial(COMPLETE, refusal(0), first, second);
        var weights = new HabitWeights(Map.of(pattern(Side.RED, ASSAULT), 4.0));
        var result = refine(base, weights);
        double one = option(result, "first").observations().doubleValue();
        double two = option(result, "second").observations().doubleValue();
        assertEquals(8.0 / 3, one, 1e-13);
        assertEquals(4.0 / 3, two, 1e-13);
        assertEquals(4.0, one + two, 1e-13);
        assertEquals(BigDecimal.ZERO, option(result, "wait").observations());
        assertEquals(result, refine(initial(COMPLETE, second, first, refusal(0)), weights));
        normalized(result);
    }

    @Test
    void otherActorAndOmittedHabitDoNotDiluteIncludedResponses() {
        var attack = assault("attack", FIRST, 10);
        var retreat = scored("retreat", SECOND, ResponseStep.Kind.RETREAT, 10, RETREAT);
        var explore = scored("ruins", THIRD, ResponseStep.Kind.EXPLORE, -100, EXPLORE);
        var proposals = List.of(refusal(10), attack, retreat, explore);
        var base = InitialResponsePass.INSTANCE.analyze(new ResponseQuery(Side.ORANGE, 50,
                ResponseFixtures.ACTIVE, proposals, ResponseQuery.Mode.MODEL));
        var weights = new HabitWeights(Map.of(pattern(Side.RED, RETREAT), 10.0,
                pattern(Side.ORANGE, EXPLORE), 20.0, pattern(Side.ORANGE, ASSAULT), 4.0));
        var report = refine(base, weights);
        probability(report, "attack", 2.0 / 3);
        probability(report, "retreat", 1.0 / 6);
        probability(report, "wait", 1.0 / 6);
        probability(report, "ruins", 0);
        normalized(report);
    }

    @Test
    void verySmallInitialWeightRemainsPositiveWithoutExpandingTheWholeDecimal() {
        var base = initial(COMPLETE, refusal(0), assault("rare", FIRST, -1_000_000_000));
        assertEquals(1, option(base, "rare").initial().signum());
        assertEquals(0.0, option(base, "rare").initial().doubleValue());
        var weight = new HabitWeights(Map.of(pattern(Side.RED, ASSAULT), 1.0));
        var refined = refine(base, weight);
        probability(refined, "rare", 0.2);
        probability(refined, "wait", 0.8);
        normalized(refined);
    }

    @Test
    void oldWeightDecaysAndOnlyOnePossibleAnswerKeepsFullProbability() {
        var base = initial(COMPLETE, refusal(0), assault("first", FIRST, 0));
        for (var entry : Map.of(1.0, 0.60, 2.0, 2.0 / 3, 4.0, 0.75, 8.0, 5.0 / 6, 16.0, 0.90).entrySet()) {
            var weights = new HabitWeights(Map.of(pattern(Side.RED, ASSAULT), entry.getKey()));
            probability(refine(base, weights), "first", entry.getValue());
        }
        var only = initial(COMPLETE, refusal(0));
        probability(refine(only, new HabitWeights(Map.of(pattern(Side.RED, ASSAULT), 16.0))), "wait", 1);
    }

    private static HabitWeights.Decision pattern(Side actor, HabitPattern pattern) {
        return new HabitWeights.Decision(actor, pattern.action(), pattern.context());
    }

    private static ResponseForecast refine(ResponseForecast report, HabitWeights weights) {
        return HabitResponsePass.INSTANCE.analyze(new HabitResponseQuery(report, weights));
    }
}
