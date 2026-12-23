package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import java.util.Optional;

/**
 * Сведения о позиции для расчёта выпуска. Заказы, налоги и содержимое руин сюда не входят.
 * Все методы читают одну неизменяемую позицию.
 */
public interface ReleaseView {
    /** {@return география партии с выходами замков к воде} */
    WorldMap map();

    /**
     * Определяет владельца даже для пустого замка.
     *
     * @param cell клетка карты
     * @return владелец замка или стека, пустое значение для свободной полевой клетки
     */
    Optional<Owner> ownerAt(Cell cell);

    /**
     * Считает всех воинов на месте вместе с кораблями и пассажирами.
     *
     * @param cell клетка поля или любая из четырёх клеток замка
     * @return численность стека или общего гарнизона, ноль для пустого места
     */
    int countAt(Cell cell);

    /**
     * Проверяет возможность пройти через руины.
     *
     * @param cell клетка руин
     * @return истина, если руины уже взяты
     */
    boolean ruinsTaken(Cell cell);
}
