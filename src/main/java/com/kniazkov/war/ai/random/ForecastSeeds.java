package com.kniazkov.war.ai.random;

import java.util.Random;
import java.util.random.RandomGenerator;

/**
 * Начальные значения для продолжений в прогнозе ИИ. До запуска задач анализатор упорядочивает
 * продолжения и присваивает им номера. Для всех сравниваемых планов используется одна нумерация.
 * Готовую таблицу можно читать из разных потоков.
 */
public final class ForecastSeeds {
    private final long[] seeds;

    /**
     * Готовит последовательность первой версии для одного сравнения планов.
     * @param count число пронумерованных продолжений
     * @throws IllegalArgumentException если число продолжений отрицательно
     */
    public ForecastSeeds(int count) {
        if (count < 0) {
            throw new IllegalArgumentException("Отрицательное число продолжений");
        }
        var source = new Random(0L);
        seeds = new long[count];
        for (int index = 0; index < count; index++) {
            seeds[index] = source.nextLong();
        }
    }

    /**
     * Создаёт отдельный генератор для одного запуска продолжения.
     * @param index номер продолжения с нуля
     * @return новый генератор, начинающий с закреплённого за номером значения
     * @throws IndexOutOfBoundsException если номер отсутствует в таблице
     */
    public RandomGenerator generator(int index) {
        return new Random(seeds[index]);
    }
}
