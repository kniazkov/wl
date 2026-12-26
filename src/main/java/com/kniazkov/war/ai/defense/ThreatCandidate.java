package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Objects;
import java.util.Set;

/**
 * Проверяемая угроза по известным ссылкам в текущей условной ветви.
 * @param attacker цвет нападающего
 * @param origin исходная клетка
 * @param members выбранные бойцы
 * @param target цель нападения
 * @param excluded недоступные участники и носители
 */
public record ThreatCandidate(Side attacker, Cell origin, Set<FighterRef> members, Cell target,
                              Set<FighterRef> excluded) {
    /** Устойчивый порядок независимых запросов. */
    public static final Comparator<ThreatCandidate> ORDER = Comparator.comparing(ThreatCandidate::attacker)
            .thenComparing(ThreatCandidate::target, Cell.ROW_ORDER)
            .thenComparing(ThreatCandidate::origin, Cell.ROW_ORDER)
            .thenComparing(ThreatCandidate::members, ThreatCandidate::compare)
            .thenComparing(ThreatCandidate::excluded, ThreatCandidate::compare);

    /** Фиксирует ссылки, сохраняя возможность сообщить о неверном составе. */
    public ThreatCandidate {
        Objects.requireNonNull(attacker);
        Objects.requireNonNull(origin);
        Objects.requireNonNull(target);
        members = Set.copyOf(members);
        excluded = Set.copyOf(excluded);
    }

    private static int compare(Set<FighterRef> left, Set<FighterRef> right) {
        return Arrays.compare(left.stream().sorted(FighterRef.ORDER).toArray(FighterRef[]::new),
                right.stream().sorted(FighterRef.ORDER).toArray(FighterRef[]::new), FighterRef.ORDER);
    }
}
