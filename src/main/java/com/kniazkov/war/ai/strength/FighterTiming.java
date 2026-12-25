package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Личная оценочная сила и результаты P07 для одного бойца.
 * @param owner сторона
 * @param fighter собственный номер или видимый значок
 * @param origin исходное место
 * @param strength личная сила без поддержки, стен и случайного броска
 * @param targets сроки по интересующим замкам, допускаются несколько вариантов для одной цели
 */
public record FighterTiming(Side owner, FighterRef fighter, Cell origin, double strength, List<TargetTiming> targets) {
    /** Фиксирует входные данные и проверяет оценочную силу. */
    public FighterTiming {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(fighter, "fighter");
        Objects.requireNonNull(origin, "origin");
        targets = unique(targets);
        if (!Double.isFinite(strength) || strength < 0
                || targets.stream().anyMatch(target -> target.owner() == owner)) {
            throw new IllegalArgumentException("Неверная личная сила или собственный замок в целях");
        }
    }

    private static List<TargetTiming> unique(List<TargetTiming> targets) {
        Map<Cell, TargetTiming> castles = new HashMap<>();
        targets.forEach(target -> castles.merge(target.castle(), target, FighterTiming::earlier));
        return castles.values().stream().sorted(Comparator.comparing(TargetTiming::owner)
                .thenComparing(TargetTiming::castle, Cell.ROW_ORDER)).toList();
    }

    private static TargetTiming earlier(TargetTiming a, TargetTiming b) {
        if (a.owner() != b.owner()) {
            throw new IllegalArgumentException("Разные владельцы одной цели в одном снимке");
        }
        if (a.round().isEmpty()) {
            return b;
        }
        return b.round().isPresent() && b.round().getAsInt() < a.round().getAsInt() ? b : a;
    }

}
