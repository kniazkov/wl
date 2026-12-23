package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import java.util.Optional;

/** Осмотр карты от лица одной стороны в одной позиции. Для человека и ИИ действуют одинаковые ограничения. */
public interface Inspection {
    /**
     * Показывает вражеский или нейтральный замок по любой из четырёх его клеток.
     * @param cell клетка карты
     * @return доступные сведения, пустой результат в своём замке или вне замка
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    Optional<CastleInspectionView> castle(Cell cell);
}
