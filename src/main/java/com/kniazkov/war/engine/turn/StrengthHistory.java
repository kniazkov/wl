package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.strength.RoundStrength;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Подтверждённые оценки начала раундов каждого наблюдателя, не общая для всех таблица.
 * @param bySide четыре последние записи каждой стороны (или меньше при неполной истории)
 */
public record StrengthHistory(Map<Side, Map<Integer, RoundStrength>> bySide) {
    /** Начальная история или история сохранения прежнего формата. */
    public static final StrengthHistory EMPTY = new StrengthHistory(Map.of());

    /** Число раундов, необходимых для сравнения с R - 3. */
    public static final int LIMIT = 4;

    /** Проверяет и фиксирует вложенные записи. */
    public StrengthHistory {
        var copy = new EnumMap<Side, Map<Integer, RoundStrength>>(Side.class);
        bySide.forEach((side, rounds) -> {
            if (rounds.isEmpty() || rounds.size() > LIMIT) {
                throw new IllegalArgumentException("Недопустимая длина истории силы");
            }
            rounds.forEach((round, value) -> {
                if (round != value.round() || !value.sides().containsKey(side)) {
                    throw new IllegalArgumentException("Неверный ключ или наблюдатель оценки");
                }
            });
            copy.put(side, Map.copyOf(rounds));
        });
        bySide = Map.copyOf(copy);
    }

    /**
     * Выдаёт историю только одного цвета.
     * @param observer наблюдатель
     * @return неизменяемые снимки его оценок
     */
    public Map<Integer, RoundStrength> of(Side observer) {
        return bySide.getOrDefault(observer, Map.of());
    }

    StrengthHistory record(Side observer, int round, Set<Side> active, RoundStrength value) {
        if (value.round() != round || !value.sides().keySet().equals(active) || !active.contains(observer)) {
            throw new IllegalArgumentException("Оценка не соответствует действующим сторонам или раунду");
        }
        if (of(observer).containsKey(round)) {
            return this;
        }
        var rounds = new HashMap<>(of(observer));
        rounds.entrySet().removeIf(entry -> entry.getKey() < Math.max(1, round - 3));
        rounds.put(round, value);
        var copy = new EnumMap<Side, Map<Integer, RoundStrength>>(Side.class);
        copy.putAll(bySide);
        copy.put(observer, rounds);
        return new StrengthHistory(copy);
    }

    void validate(int round, Set<Side> participants) {
        bySide.forEach((observer, values) -> values.values().forEach(saved -> {
            if (saved.round() > round || !participants.contains(observer)
                    || !participants.containsAll(saved.sides().keySet())) {
                throw new IllegalArgumentException("Оценка из будущего раунда или неизвестного участника");
            }
        }));
    }
}
