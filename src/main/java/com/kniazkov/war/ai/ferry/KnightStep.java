package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Обычный приказ в расписании переброски P05/P06.
 * @param round раунд относительно снимка
 * @param carrier носитель или сам рыцарь
 * @param preparation самостоятельный выход транспорта к встрече
 * @param from начало
 * @param to конец
 * @param members выделенный состав
 * @param path проверенный путь
 * @param action завершающее действие P03
 * @param remaining остатки выбранных после оплаты
 * @param left оставшиеся на исходной клетке
 * @param occupants ожидаемый состав прибытия (неизвестен после боя)
 */
public record KnightStep(int round, UnitId carrier, boolean preparation, Cell from, Cell to,
                         Set<UnitId> members, List<Cell> path, Action action, Map<UnitId, Integer> remaining,
                         List<Unit> left, List<Unit> occupants) {
    /** Фиксирует все составы и остатки. */
    public KnightStep {
        members = Set.copyOf(members);
        path = List.copyOf(path);
        remaining = Map.copyOf(remaining);
        left = List.copyOf(left);
        occupants = List.copyOf(occupants);
    }

    /** {@return обычный игровой приказ с точным выделением участников} */
    public FieldCommand.MoveTo command() {
        return new FieldCommand.MoveTo(members, to);
    }
}
