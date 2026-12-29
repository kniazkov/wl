package com.kniazkov.war.ui.map.vector.water;

/**
 * Полуоткрытый диапазон клеток-владельцев фигур рабочего блока.
 * @param left первая колонка
 * @param top первая строка
 * @param right исключённая правая колонка
 * @param bottom исключённая нижняя строка
 */
public record WaveOwners(int left, int top, int right, int bottom) {
    /** {@return число владельцев} */
    public int count() {
        return Math.multiplyExact(right - left, bottom - top);
    }
}
