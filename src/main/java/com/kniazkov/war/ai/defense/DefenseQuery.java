package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import java.util.List;
import java.util.Objects;

/**
 * Запрос P09 на возможную оборону нескольких замков одной стороны.
 * @param graph исходные факты P01
 * @param owner цвет обороняющегося
 * @param attacks сроки штурмов
 * @param reserves конкретные допустимые к рассмотрению составы
 */
public record DefenseQuery(PositionGraph graph, Owner owner, List<AttackDeadline> attacks,
                           List<Reserve> reserves) {
    /** Проверяет цели и фиксирует неизменяемые входные данные. */
    public DefenseQuery {
        Objects.requireNonNull(graph, "graph");
        Objects.requireNonNull(owner, "owner");
        attacks = attacks.stream().distinct().toList();
        reserves = reserves.stream().distinct().toList();
        if (owner == Owner.NEUTRAL && !reserves.isEmpty()) {
            throw new IllegalArgumentException("У нейтрального замка нет резервов");
        }
        var facts = graph.facts();
        for (var attack : attacks) {
            var cell = attack.castle();
            if (!facts.map().contains(cell) || attack.attack().round() < graph.round()
                    || attack.attack().side() == owner || facts.ownerAt(cell).orElse(null) != owner
                    || facts.map().objectAt(cell).filter(object -> object.type() == MapObject.Type.CASTLE
                    && object.origin().equals(cell)).isEmpty()) {
                throw new IllegalArgumentException("Неверный срок или замок обороны");
            }
        }
    }

    /**
     * Собирает стандартные группы из видимых и собственных войск. Можно явно
     * передать другие составы, например выбранные более ранним проходом.
     * @param graph исходный снимок
     * @param owner владелец городов
     * @param attacks сроки штурмов
     * @return запрос с доступными кандидатами
     */
    public static DefenseQuery from(PositionGraph graph, Owner owner, List<AttackDeadline> attacks) {
        return new DefenseQuery(graph, owner, attacks, owner instanceof Side side
                ? new DefenseForces(graph, side).reserves() : List.of());
    }
}
