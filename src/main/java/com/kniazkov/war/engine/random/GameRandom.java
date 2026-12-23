package com.kniazkov.war.engine.random;

import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.random.RandomGenerator;

/**
 * Неизменяемые состояния трёх последовательностей партии. Каждое действие получает собственный
 * временный генератор. Порядок вычисления других ветвей и отказ от результата не меняют снимок.
 *
 * @param combat состояние для боёв
 * @param recruitment состояние для предложений рыцарей
 * @param desertion состояние для выбора дезертиров
 */
public record GameRandom(long combat, long recruitment, long desertion) {
    /**
     * Один раз разделяет начальное значение новой партии по назначениям.
     * При восстановлении используем три сохранённых значения через конструктор записи.
     * @param seed начальное значение партии
     * @return начальные состояния в порядке боя, найма и дезертирства
     */
    public static GameRandom initial(long seed) {
        var source = new SplitMix64(seed);
        return new GameRandom(source.nextLong(), source.nextLong(), source.nextLong());
    }

    /**
     * Выполняет все броски одного боя.
     * @param <T> тип итога боя
     * @param action расчёт с локальным генератором
     * @return итог боя и обновлённые состояния
     */
    public <T> RandomResult<T> forCombat(Function<RandomGenerator, T> action) {
        return draw(combat, action, next -> new GameRandom(next, recruitment, desertion));
    }

    /**
     * Разыгрывает данные найма.
     * @param <T> тип результата
     * @param action расчёт с локальным генератором
     * @return результат и обновлённые состояния
     */
    public <T> RandomResult<T> forRecruitment(Function<RandomGenerator, T> action) {
        return draw(recruitment, action, next -> new GameRandom(combat, next, desertion));
    }

    /**
     * Передаёт расчёту жалования источник для выбора дезертиров.
     * @param <T> тип результата
     * @param action расчёт с локальным генератором
     * @return результат выплаты и обновлённые состояния
     */
    public <T> RandomResult<T> forDesertion(Function<RandomGenerator, T> action) {
        return draw(desertion, action, next -> new GameRandom(combat, recruitment, next));
    }

    private <T> RandomResult<T> draw(long state, Function<RandomGenerator, T> action,
                                     LongFunction<GameRandom> update) {
        var source = new SplitMix64(state);
        T value = action.apply(source);
        GameRandom next = source.state() == state ? this : update.apply(source.state());
        return new RandomResult<>(value, next);
    }
}
