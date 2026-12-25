package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Расчёт по неизменной позиции: путь, границы ходов и отдельно разрешённое действие у цели.
 * @param status достижимость в рассматриваемой обстановке
 * @param path выбранный путь, включая клетку цели
 * @param stops положения перед ожиданием нового собственного хода
 * @param pauses места подбора, где нужно пересмотреть дальнейший прогноз после решения игрока
 * @param arrival место, где заканчивается движение или возможно последнее действие
 * @param lastStep последнее разрешённое действие, если цель достижима
 */
public record RouteForecast(Status status, List<Cell> path, List<Visit> stops, List<Visit> pauses,
                            Optional<Visit> arrival, Optional<LastStep> lastStep) {
    /** Фиксирует результат для повторного анализа. */
    public RouteForecast {
        path = List.copyOf(path);
        stops = List.copyOf(stops);
        pauses = List.copyOf(pauses);
    }

    /** {@return отсутствие допустимого пути или выбранных воинов} */
    public static RouteForecast unreachable() {
        return new RouteForecast(Status.UNREACHABLE, List.of(), List.of(), List.of(),
                Optional.empty(), Optional.empty());
    }

    /** Возможность исполнения при неизменной занятости и составе. */
    public enum Status {
        /** До цели есть допустимый путь. */
        REACHED,
        /** Остановка у переполненной своей клетки до освобождения места. */
        BLOCKED,
        /** Нет допустимого пути или действия. */
        UNREACHABLE
    }

    /** Семантика последней клетки. Бой и обследование не считаются простым входом. */
    public enum Action {
        /** Вход в свободное или своё место. */
        ENTER,
        /** Штурм замка или нападение на стек. */
        ATTACK,
        /** Обследование охраняемых руин. */
        EXPLORE,
        /** Посадка с берега. */
        BOARD,
        /** Высадка на сушу. */
        LAND
    }

    /**
     * Положение отряда в пределах собственного хода.
     * @param cell место отряда
     * @param round число переходов к следующему раунду от исходной позиции
     * @param remaining остатки в точном соответствии с номерами участников
     */
    public record Visit(Cell cell, int round, Map<UnitId, Integer> remaining) {
        /** Фиксирует неизменяемые остатки. */
        public Visit {
            remaining = Map.copyOf(remaining);
        }
    }

    /**
     * Последний допустимый шаг. Исход боя не моделируется.
     * @param target место назначения
     * @param action смысл последнего шага
     * @param after ожидаемый запас каждого участника после оплаты действия
     */
    public record LastStep(Cell target, Action action, Map<UnitId, Integer> after) {
        /** Фиксирует остатки после действия. */
        public LastStep {
            after = Map.copyOf(after);
        }
    }
}
