package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import java.util.Comparator;

/** Первый приказ варианта. При равной выгоде сначала выбираем более надёжное и близкое действие. */
record Proposal(Company group, Cell target, double score, double chance, int distance) {
    static final Comparator<Proposal> ORDER = Comparator.comparingDouble(Proposal::score).reversed()
            .thenComparing(Comparator.comparingDouble(Proposal::chance).reversed())
            .thenComparingInt(Proposal::distance)
            .thenComparing(Proposal::target, Position::compare)
            .thenComparing(item -> item.group().origin(), Position::compare)
            .thenComparing(item -> item.group().units().getFirst().id());

    boolean profitable() {
        return score > 0;
    }
}
