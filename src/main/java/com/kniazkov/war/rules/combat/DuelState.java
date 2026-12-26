package com.kniazkov.war.rules.combat;

import java.util.OptionalInt;

/** Достаточное состояние для всех оставшихся независимых бросков. */
record DuelState(DuelQueue attack, DuelQueue defense, int duels) {
    static DuelState start(BattleScenario scenario) {
        return new DuelState(DuelQueue.start(scenario.attackers(), scenario.ground()),
                DuelQueue.start(scenario.defenders(), scenario.ground()), 0);
    }

    DuelState ordered(boolean ground) {
        return new DuelState(attack.ordered(ground), defense.ordered(ground), duels);
    }

    boolean terminal() {
        return attack.empty() || defense.empty();
    }

    int wins(BattleScenario scenario) {
        return Duel.victories(Duel.INSTANCE.rating(attack.active(), OptionalInt.empty()),
                Duel.INSTANCE.rating(defense.active(), scenario.target().walls()));
    }

    DuelState next(BattleScenario scenario, boolean won) {
        return won ? new DuelState(attack, defense.defeated(scenario), duels + 1)
                : new DuelState(attack.defeated(scenario), defense, duels + 1);
    }
}
