package com.kniazkov.war.ai.habit;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.view.habit.Observation;
import java.util.HashMap;
import java.util.Map;

/** P02: старение наблюдений соперников без изменения позиции и расходования случайных чисел. */
public enum HabitPass implements Pass<PositionGraph, HabitWeights> {
    /** Один чистый проход без собственного состояния. */
    INSTANCE;

    @Override
    public HabitWeights analyze(PositionGraph graph) {
        Map<HabitWeights.Decision, Double> result = new HashMap<>();
        var history = graph.observations();
        history.keySet().stream().sorted(Observation.ORDER).forEach(event -> {
            var key = new HabitWeights.Decision(event.opponent(), event.action(), event.context());
            int age = graph.round() - event.round();
            // Считаем каждый раз от исходного события, не подвергаем округлению прежний прогноз.
            double weight = StrictMath.pow(2.0, -age / 10.0) * history.get(event);
            result.merge(key, weight, Double::sum);
        });
        return new HabitWeights(result);
    }
}
