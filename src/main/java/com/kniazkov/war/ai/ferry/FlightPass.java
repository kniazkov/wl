package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.ai.pass.Pass;

/** P05: переброска рыцаря со сменой летающих спутников. */
public enum FlightPass implements Pass<KnightJourney, KnightPlans> {
    /** Чистый расчёт по одному снимку. */
    INSTANCE;

    @Override
    public KnightPlans analyze(KnightJourney query) {
        return new KnightTransport(query, false).analyze();
    }
}
