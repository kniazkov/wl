package com.kniazkov.war.ui.map.vector.river;

/** Один регион всех четырёх принятых фаз речного декора A–D. */
public final class RiverDecorPlan {
    final RiverWavePlan waves;
    final RiverStreakPlan streaks;
    final RiverBankPlan banks;
    final RiverStonePlan stones;
    final RiverDecor owner;

    RiverDecorPlan(RiverWavePlan waves, RiverStreakPlan streaks, RiverBankPlan banks, RiverStonePlan stones,
                   RiverDecor owner) {
        this.waves = waves;
        this.streaks = streaks;
        this.banks = banks;
        this.stones = stones;
        this.owner = owner;
    }

    void validate(RiverDecor decor) {
        if (owner != decor) {
            throw new IllegalArgumentException("План декора принадлежит другой реке");
        }
    }
}
