package com.kniazkov.war.session;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.response.HabitPattern;
import com.kniazkov.war.ai.response.HabitResponsePass;
import com.kniazkov.war.ai.response.HabitResponseQuery;
import com.kniazkov.war.ai.response.InitialResponsePass;
import com.kniazkov.war.ai.response.ResponseEvaluation;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import com.kniazkov.war.ai.response.ResponseQuery;
import com.kniazkov.war.ai.response.ResponseStep;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Проверяет P15 на реальной истории P02 после команд и автосохранения. */
final class ResponseHistoryOracle {
    private ResponseHistoryOracle() {
    }

    static void check(GameState game, double weight) {
        var snapshot = game.snapshot();
        var graph = new PositionGraph(new SessionPosition(game).forPlayer(Side.BLUE));
        var plan = new ResponsePlan(List.of(new ResponseStep(ResponseStep.Kind.ASSAULT, Optional.empty(),
                Orders.ENEMY, Set.of(), "контрольный ответ")));
        var scores = new ResponseEvaluation.Scored(0);
        var proposals = List.of(new ResponseProposal("wait", ResponsePlan.NONE, scores, Set.of(), Set.of()),
                new ResponseProposal("attack", plan, scores, Set.of(),
                        Set.of(new HabitPattern(HabitAction.ASSAULT, HabitContext.CASTLE))));
        var initial = InitialResponsePass.INSTANCE.analyze(new ResponseQuery(Side.RED, 50,
                Set.of(Side.RED, Side.ORANGE, Side.BLUE), proposals, ResponseQuery.Mode.COMPLETE));
        var request = HabitResponseQuery.of(initial, graph);
        var result = HabitResponsePass.INSTANCE.analyze(request);
        var attack = result.options().stream().filter(item -> item.candidate().plan().equals(plan))
                .findFirst().orElseThrow();
        assertEquals(weight, attack.observations().doubleValue());
        assertEquals((2 + weight) / (4 + weight), attack.probability().doubleValue(), 1e-13);
        assertEquals(result, HabitResponsePass.INSTANCE.analyze(request));
        assertEquals(snapshot, game.snapshot());
    }
}
