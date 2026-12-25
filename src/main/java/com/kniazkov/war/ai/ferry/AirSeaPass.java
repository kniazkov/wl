package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.ai.pass.Pass;

/** P06: переброска рыцаря с чередованием полёта и плавания по правилам P03/P04. */
public enum AirSeaPass implements Pass<KnightJourney, KnightPlans> {
    /** Чистый расчёт, включая допустимые встречи с кораблями. */
    INSTANCE;

    @Override
    public KnightPlans analyze(KnightJourney query) {
        return new KnightTransport(query, true).analyze();
    }

    /** P07 может начинаться с восстановленным движением всей стороны. */
    KnightPlans analyze(KnightJourney query, FleetBoard initial) {
        return new KnightTransport(query, true).analyze(new KnightProjection(query, initial));
    }
}
