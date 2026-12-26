package com.kniazkov.war.core.map;

/** Неизменяемые координаты и канонические места объектов одной конкретной карты. */
public interface IndexedGeometry {
    /** {@return число клеток квадратной карты} */
    int count();

    /**
     * Возвращает клетку по индексу в порядке строк.
     * @param index индекс от нуля до числа клеток минус один
     * @return неизменяемые координаты клетки
     * @throws IndexOutOfBoundsException если индекс вне карты
     */
    Cell cell(int index);

    /**
     * Приводит занимаемую объектом клетку к индексу его верхнего левого угла.
     * @param index исходная клетка
     * @return каноническое место объекта или исходный индекс свободной клетки
     * @throws IndexOutOfBoundsException если индекс вне карты
     */
    int site(int index);

    /**
     * Проверяет принадлежность клетки площади замка.
     * @param index клетка карты
     * @return истина для любой из четырёх клеток замка
     * @throws IndexOutOfBoundsException если индекс вне карты
     */
    boolean castle(int index);
}
