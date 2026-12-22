package com.kniazkov.war.ai.distance;

import com.kniazkov.war.core.map.Cell;
import java.util.OptionalInt;

/**
 * Неизменяемая оценка затрат до подходов к цели по открытой карте.
 * Позиции отрядов, запасы очков и смена транспорта в оценку не входят.
 */
@FunctionalInterface
public interface DistanceField {
    /**
     * Возвращает наименьшую суммарную цену пути до любой подходящей клетки первого кольца.
     * Ноль означает, что отряд уже у цели. Штурм или вход в цель оплачивается отдельно.
     *
     * @param start исходная клетка
     * @return очки движения или пустой результат, если целей нет, путь недоступен или старт внутри цели
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    OptionalInt from(Cell start);
}
