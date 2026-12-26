package com.kniazkov.war.ai.response;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Фиксированные канонические ответы одного наблюдаемого хода. */
final class ResponseFixtures {
    static final Side ACTOR = Side.RED;
    static final Set<Side> ACTIVE = Set.of(Side.RED, Side.BLUE, Side.ORANGE);
    static final HabitPattern ASSAULT = new HabitPattern(HabitAction.ASSAULT, HabitContext.CASTLE);
    static final HabitPattern RETREAT = new HabitPattern(HabitAction.RETREAT, HabitContext.CASTLE);
    static final HabitPattern EXPLORE = new HabitPattern(HabitAction.EXPLORE, HabitContext.RUINS);
    static final Cell FIRST = new Cell(12, 10);
    static final Cell SECOND = new Cell(20, 10);
    static final Cell THIRD = new Cell(34, 10);

    private ResponseFixtures() {
    }

    static ResponseProposal refusal(double z) {
        return new ResponseProposal("wait", ResponsePlan.NONE, new ResponseEvaluation.Scored(z), Set.of(), Set.of());
    }

    static ResponseProposal assault(String key, Cell target, double z) {
        return scored(key, target, ResponseStep.Kind.ASSAULT, z, ASSAULT);
    }

    static ResponseProposal scored(String key, Cell target, ResponseStep.Kind kind, double z, HabitPattern habit) {
        return new ResponseProposal(key, plan(kind, target, ""), new ResponseEvaluation.Scored(z),
                Set.of(), Set.of(habit));
    }

    static ResponsePlan plan(ResponseStep.Kind kind, Cell target, String detail) {
        var origin = new Cell(5, 5);
        var fighter = new FighterRef.Visible(origin, 0, UnitCatalog.V1.knight());
        return new ResponsePlan(List.of(new ResponseStep(kind, Optional.of(origin), target, Set.of(fighter), detail)));
    }

    static ResponseForecast initial(ResponseQuery.Mode mode, ResponseProposal... proposals) {
        return InitialResponsePass.INSTANCE.analyze(new ResponseQuery(ACTOR, 45, ACTIVE, List.of(proposals), mode));
    }

    static ResponseOption option(ResponseForecast report, String key) {
        return report.options().stream().filter(item -> item.candidate().keys().contains(key))
                .findFirst().orElseThrow();
    }

    static void probability(ResponseForecast report, String key, double expected) {
        assertEquals(expected, option(report, key).probability().doubleValue(), 1e-13);
    }

    static void normalized(ResponseForecast report) {
        var sum = report.options().stream().map(ResponseOption::probability).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(1.0, sum.doubleValue(), 1e-14);
    }
}
