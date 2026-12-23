package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import java.util.Optional;

/** Осмотр карты от лица одной стороны в одной позиции. Для человека и ИИ действуют одинаковые ограничения. */
public interface Inspection {
    /**
     * Показывает весь вражеский стек на клетке вне замка независимо от заданий его участников.
     * @param cell клетка карты
     * @return состав стека, пустой результат на свободной клетке, в своём стеке или в любом замке
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @see #castle(Cell)
     */
    Optional<StackInspectionView> stack(Cell cell);

    /**
     * Показывает вражеский или нейтральный замок по любой из четырёх его клеток.
     * @param cell клетка карты
     * @return доступные сведения, пустой результат в своём замке или вне замка
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    Optional<CastleInspectionView> castle(Cell cell);
}
