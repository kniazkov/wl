package com.kniazkov.war.engine.random;

import java.util.random.RandomGenerator;

/**
 * Локальный генератор одного игрового действия по правилам первой версии.
 * Состояние перед очередным шагом целиком помещается в {@code long}.
 * При сложении и умножении используем младшие 64 бита результата.
 */
final class SplitMix64 implements RandomGenerator {
    private static final long STEP = 0x9E3779B97F4A7C15L;
    private static final long RANGE = 1L << Integer.SIZE;

    private long state;

    SplitMix64(long state) {
        this.state = state;
    }

    long state() {
        return state;
    }

    @Override
    public long nextLong() {
        state += STEP;
        long value = state;
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    /**
     * Выбирает индекс по старшим 32 битам очередного числа. Отбрасывает неполный
     * последний блок, чтобы у всех индексов было поровну возможных исходов.
     * @param bound число вариантов
     * @return индекс от нуля до {@code bound - 1}, при единственном варианте без расхода числа
     * @throws IllegalArgumentException если вариантов нет
     */
    @Override
    public int nextInt(int bound) {
        if (bound < 1) {
            throw new IllegalArgumentException("Число вариантов должно быть положительным");
        }
        if (bound == 1) {
            return 0;
        }
        long limit = RANGE - RANGE % bound;
        long value;
        do {
            value = nextLong() >>> Integer.SIZE;
        } while (value >= limit);
        return (int) (value % bound);
    }
}
