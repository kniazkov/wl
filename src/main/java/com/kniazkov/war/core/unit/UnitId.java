package com.kniazkov.war.core.unit;

/**
 * Постоянный номер воина в пределах партии. Все стороны, нейтральные гарнизоны,
 * рыцари и корабли используют одну последовательность.
 *
 * @param value номер, начиная с единицы
 */
public record UnitId(long value) implements Comparable<UnitId> {
    /**
     * Проверяет номер при создании и восстановлении из сохранения.
     *
     * @throws IllegalArgumentException если номер неположительный
     */
    public UnitId {
        if (value < 1) {
            throw new IllegalArgumentException("Недопустимый номер воина " + value);
        }
    }

    @Override
    public int compareTo(UnitId other) {
        return Long.compare(value, other.value);
    }
}
