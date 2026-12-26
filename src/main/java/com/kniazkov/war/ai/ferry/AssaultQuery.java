package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.PositionKey;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Запрос P07 на первый возможный удар по конкретной вражеской цели.
 * @param view снимок сведений одной стороны
 * @param origin исходная клетка выбранных воинов
 * @param members заданные участники, которых нужно доставить к атаке
 * @param target вражеский стек или замок, допускается любая из четырёх клеток замка
 * @param moment момент начала отсчёта
 * @param excluded занятый другими задачами транспорт
 */
public record AssaultQuery(Inspection view, Cell origin, Set<UnitId> members, Cell target, Moment moment,
                           Set<UnitId> excluded) {
    /** Фиксирует исходный состав и ограничения. */
    public AssaultQuery {
        members = Set.copyOf(members);
        excluded = Set.copyOf(excluded);
    }

    /**
     * Формирует воспроизводимый ключ расчёта вместе с ключом снимка.
     * @param position ключ наблюдателя, поставившего задачу
     * @return параметры и фактические остатки выбранных воинов
     */
    public Key key(PositionKey position) {
        var points = members.stream().filter(id -> view.ownUnit(id).isPresent())
                .collect(Collectors.toUnmodifiableMap(id -> id,
                        id -> view.ownUnit(id).orElseThrow().unit().remainingMovement()));
        return new Key(position, origin, target, members, points, moment, excluded);
    }

    /** От какого состояния движения отсчитывается срок. */
    public enum Moment {
        /** Начало полного хода стороны с восстановленными очками. */
        FULL_TURN,
        /** Фактические остатки текущей операции. */
        CURRENT
    }

    /**
     * Ключ анализа P07; версия снимка охватывает состояние всех возможных носителей.
     * @param position исходный сеанс, версия и сторона
     * @param origin откуда начинается путь
     * @param target цель удара
     * @param members номера выбранных воинов
     * @param points остатки перед началом отсчёта
     * @param moment режим отсчёта
     * @param excluded недоступные носители
     */
    public record Key(PositionKey position, Cell origin, Cell target, Set<UnitId> members,
                      Map<UnitId, Integer> points, Moment moment, Set<UnitId> excluded) {
        /** Сохраняет неизменяемые параметры. */
        public Key {
            members = Set.copyOf(members);
            points = Map.copyOf(points);
            excluded = Set.copyOf(excluded);
        }
    }
}
