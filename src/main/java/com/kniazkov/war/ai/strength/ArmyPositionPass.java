package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.pass.Pass;

/** Связывает результаты P07 с P08 для актуального графа сведений одного наблюдателя. */
public enum ArmyPositionPass implements Pass<PositionGraph, ArmyStrengthReport> {
    /** Чистый расчёт общей угрозы по всем известным сторонам. */
    INSTANCE;

    @Override
    public ArmyStrengthReport analyze(PositionGraph graph) {
        return ArmyStrengthPass.INSTANCE.analyze(ArmyStrengthInput.from(graph));
    }
}
