package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import java.util.Comparator;

/** Одна возможность пополнения. Для обороны и десанта местом сбора служит сам замок. */
record Recruit(Cell town, Cell target, Training training, int count, double protection, double value) {
    static final Comparator<Recruit> ORDER = Comparator.comparingInt(Recruit::priority).reversed()
            .thenComparing(Comparator.comparingDouble(Recruit::merit).reversed())
            .thenComparingInt(item -> item.training().first())
            .thenComparing(Recruit::town, Position::compare)
            .thenComparingInt(item -> item.training().type().battleOrder());

    private int priority() {
        if (protection >= training.type().strength()) {
            return 4;
        }
        if (training.spent() > 0) {
            return 3;
        }
        if (protection > 0) {
            return 2;
        }
        return training.type().strength() >= Reinforcements.RESERVE ? 1 : 0;
    }

    private double merit() {
        return protection + value;
    }
}
