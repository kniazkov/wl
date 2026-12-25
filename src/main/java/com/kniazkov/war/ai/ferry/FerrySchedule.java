package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.unit.UnitId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Исполнимое расписание в неподвижной обстановке с пересмотром после каждого фактического действия.
 * @param steps подготовительные и основные действия в порядке исполнения
 * @param berthRound раунд окончания водного перехода
 * @param landingRound раунд, когда возможна высадка или штурм
 * @param ships корабли, назначенные этому рейсу
 */
public record FerrySchedule(List<FerryStep> steps, int berthRound, int landingRound, Set<UnitId> ships) {
    /** Фиксирует расписание. */
    public FerrySchedule {
        steps = List.copyOf(steps);
        ships = Set.copyOf(ships);
    }

    /** {@return первое действие этого хода или пустое значение, если нужно ждать} */
    public Optional<FerryStep> next() {
        return steps.stream().findFirst().filter(step -> step.round() == 0);
    }
}
