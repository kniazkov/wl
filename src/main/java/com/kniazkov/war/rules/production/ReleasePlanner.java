package com.kniazkov.war.rules.production;

import com.kniazkov.war.core.production.PlannedRelease;
import com.kniazkov.war.core.production.ReleaseRequest;
import com.kniazkov.war.core.view.ReleaseView;
import java.util.Collection;
import java.util.List;

/**
 * Общий расчёт размещения для перехода между раундами, предупреждений и прогноза ИИ.
 */
public interface ReleasePlanner {
    /** Единственный планировщик. Все временные данные принадлежат одному вызову. */
    ReleasePlanner INSTANCE = RingReleasePlanner.INSTANCE;

    /**
     * Распределяет места в порядке цветов, затем строк и столбцов замков.
     * Ни один выпуск не меняет исходную позицию и не расходует номера воинов.
     *
     * @param view доступные сведения об одной позиции
     * @param requests выпуски одного перехода, не более одного на каждый замок
     * @return неизменяемый список результатов, включая срывы, в порядке исполнения
     * @throws IllegalArgumentException если повторяется замок, неверно указан его ключ или владелец
     */
    List<PlannedRelease> plan(ReleaseView view, Collection<ReleaseRequest> requests);
}
