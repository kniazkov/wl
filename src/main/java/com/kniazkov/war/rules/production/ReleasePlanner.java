package com.kniazkov.war.rules.production;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.PlannedRelease;
import com.kniazkov.war.core.production.ReleaseRequest;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.ReleaseView;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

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

    /**
     * Ищет места для всей группы в одном замке и вокруг него в заданном порядке.
     * Занятые в ходе проверки места учитываются только внутри этого вызова.
     * @param view размещение до прихода группы
     * @param side владелец замка
     * @param castle верхняя левая клетка замка
     * @param group типы прибывающих воинов в порядке размещения
     * @return по одной клетке на воина или пустой результат, если не поместился хотя бы один
     * @throws IllegalArgumentException если замок не принадлежит стороне или список пуст
     */
    Optional<List<Cell>> planGroup(ReleaseView view, Side side, Cell castle, List<UnitType> group);
    /**
     * Ищет одно место для награды с учётом уже размещённых воинов.
     * @param view размещение в текущей позиции
     * @param side победитель
     * @param site клетка взятых руин
     * @param type тип нового воина
     * @return место в стеке победителя или на ближайшем доступном кольце
     */
    default Optional<Cell> atRuins(ReleaseView view, Side side, Cell site, UnitType type) {
        var ruins = view.map().objectAt(site).orElseThrow();
        if (!view.ruinsTaken(site) || !type.canJoinGarrison()) {
            throw new IllegalArgumentException("Нужны взятые руины и воин награды");
        }
        return new ReleaseSearch(new ReleaseOccupancy(view), side, type).find(ruins);
    }
}
