package com.kniazkov.war.ai.distance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import java.util.Optional;

/**
 * Неизменяемое поле минимальных затрат до первого кольца любой цели из заданного набора.
 * Расстояние и выбранная цель относятся к одному и тому же пути.
 */
public interface NearestField extends DistanceField {
    /**
     * Возвращает ближайшую цель по стоимости движения. При равенстве выбирает объект
     * с самой верхней начальной клеткой, в одной строке — с самой левой.
     *
     * @param start исходная клетка
     * @return объект карты или пустой результат в тех же случаях, что и у {@link #from(Cell)}
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    Optional<MapObject> targetFrom(Cell start);
}
