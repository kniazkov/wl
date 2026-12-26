package com.kniazkov.war.ai.response;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Канонический шаг предполагаемого ответа; не настоящий приказ сеанса.
 * @param kind вид действия
 * @param origin исходное место, если требуется
 * @param target цель на карте
 * @param members доступные наблюдателю ссылки на участников
 * @param detail канонические параметры действия и условия продолжения, независимые от имени навыка
 */
public record ResponseStep(Kind kind, Optional<Cell> origin, Cell target, Set<FighterRef> members, String detail) {
    static final Comparator<ResponseStep> ORDER = Comparator.comparing(ResponseStep::kind)
            .thenComparing(ResponseStep::target, Cell.ROW_ORDER)
            .thenComparing(step -> step.origin().orElse(null), Comparator.nullsFirst(Cell.ROW_ORDER))
            .thenComparing(ResponseStep::sortedMembers, ResponseStep::compareMembers)
            .thenComparing(ResponseStep::detail);

    /** Фиксирует шаг и участников; порядок перечисления бойцов не часть решения. */
    public ResponseStep {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(detail, "detail");
        members = Set.copyOf(members);
    }

    private List<FighterRef> sortedMembers() {
        return members.stream().sorted(FighterRef.ORDER).toList();
    }

    private static int compareMembers(List<FighterRef> first, List<FighterRef> second) {
        return Lexicographic.compare(first, second, FighterRef.ORDER);
    }

    /** Виды одного шага, в порядке разрешения равенства оценок. */
    public enum Kind {
        /** Штурм замка. */
        ASSAULT,
        /** Удар в поле. */
        ATTACK,
        /** Отход. */
        RETREAT,
        /** Подкрепление. */
        REINFORCE,
        /** Обычное движение. */
        MARCH,
        /** Обследование руин. */
        EXPLORE,
        /** Посещение храма. */
        TEMPLE,
        /** Посещение библиотеки. */
        LIBRARY,
        /** Покупка укреплений. */
        FORTIFY,
        /** Назначение или остановка заказа. */
        ORDER,
        /** Оплата найма. */
        HIRE,
        /** Увольнение. */
        DISMISS,
        /** Подбор предметов. */
        PICKUP,
        /** Обмен бонусами. */
        EXCHANGE
    }
}
