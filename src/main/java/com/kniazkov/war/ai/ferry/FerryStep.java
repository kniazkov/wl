package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Одно исполнимое действие расписания, включая состав в месте встречи.
 * @param kind назначение действия
 * @param round смещение от текущего раунда
 * @param ship номер корабля рейса или подготовительного выхода
 * @param from исходное место
 * @param to конечная клетка действия
 * @param members выбранные участники обычного приказа
 * @param path путь по правилам P03
 * @param occupants ожидаемый свой стек на месте прибытия, без предположений об исходе боя
 * @param remaining остатки выбранных участников после оплаты
 * @param freeSeats свободные места на клетке прибытия, неизвестны при штурме
 */
public record FerryStep(Kind kind, int round, UnitId ship, Cell from, Cell to, Set<UnitId> members,
                        List<Cell> path, List<Unit> occupants, Map<UnitId, Integer> remaining,
                        OptionalInt freeSeats) {
    /** Фиксирует составы, путь и остатки. */
    public FerryStep {
        members = Set.copyOf(members);
        path = List.copyOf(path);
        occupants = List.copyOf(occupants);
        remaining = Map.copyOf(remaining);
    }

    /** {@return обычный приказ на это действие, без специальной команды пересадки} */
    public FieldCommand.MoveTo command() {
        return new FieldCommand.MoveTo(members, to);
    }

    /** Смысл действия, доступного обычному игроку. */
    public enum Kind {
        /** Подготовительный выход пустого судна. */
        PREPARE,
        /** Перевозка десанта одним выбранным кораблём. */
        SAIL,
        /** Высадка на дружественный или свободный берег. */
        LAND,
        /** Штурм с воды, где последствия боя ещё неизвестны. */
        ATTACK_SHORE
    }
}
