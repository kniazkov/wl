package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * P09 на условной ветви. Сроки — условие расчёта, а не доказательство будущей атаки.
 * @param position неизменяемая расстановка
 * @param owner обороняющийся цвет
 * @param attacks заданные абсолютные сроки штурмов
 * @param reserves проверяемые составы
 * @param budget максимальное число независимых маршрутных проверок
 */
public record PresumedDefenseQuery(PresumedPosition position, Side owner, List<AttackDeadline> attacks,
                                   List<Reserve> reserves, int budget) {
    /** Проверяет владельца, сроки и канонический порядок. */
    public PresumedDefenseQuery {
        Objects.requireNonNull(position);
        Objects.requireNonNull(owner);
        if (!position.active().contains(owner) || budget < 0) {
            throw new IllegalArgumentException("Недопустимый цвет обороны или бюджет");
        }
        attacks = attacks.stream().distinct().sorted(Comparator.comparing(AttackDeadline::attack)
                .thenComparing(AttackDeadline::castle, Cell.ROW_ORDER)).toList();
        reserves = reserves.stream().map(item -> position.map().contains(item.origin())
                ? new Reserve(position.site(item.origin()), item.members()) : item).distinct()
                .sorted(Comparator.comparing(Reserve::origin, Cell.ROW_ORDER)
                .thenComparing(PresumedDefenseQuery::compare)).toList();
        for (var deadline : attacks) {
            if (!valid(position, owner, deadline)) {
                throw new IllegalArgumentException("Срок или замок не соответствует условной ветви");
            }
        }
    }

    private static boolean valid(PresumedPosition position, Side owner, AttackDeadline deadline) {
        return position.castles().containsKey(deadline.castle())
                && position.castles().get(deadline.castle()).owner() == owner && deadline.attack().side() != owner
                && position.active().contains(deadline.attack().side())
                && deadline.attack().compareTo(new TurnMoment(position.round(), position.actor())) >= 0;
    }

    private static int compare(Reserve first, Reserve second) {
        return Arrays.compare(first.members().stream().sorted(FighterRef.ORDER).toArray(FighterRef[]::new),
                second.members().stream().sorted(FighterRef.ORDER).toArray(FighterRef[]::new), FighterRef.ORDER);
    }
}
