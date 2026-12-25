package com.kniazkov.war.ai.graph;

import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.view.PlayerPosition;

/** P01: собирает единый граф из разрешённых сведений, текущего этапа и памяти стороны. */
public enum PositionGraphPass implements Pass<PlayerPosition, PositionGraph> {
    /** Один проход без собственного состояния и рабочих потоков. */
    INSTANCE;

    @Override
    public PositionGraph analyze(PlayerPosition input) {
        return new PositionGraph(input);
    }
}
