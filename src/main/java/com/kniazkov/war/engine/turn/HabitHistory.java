package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.habit.Observation;
import com.kniazkov.war.engine.state.WorldSnapshot;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Отдельная неизменяемая память каждого наблюдателя. Сохраняется вместе с фактическим действием.
 * @param bySide открытые события с числом исполненных решений по наблюдателям
 * @param moved номера ещё действующих заданий, движение которых уже учтено (только для ядра)
 */
public record HabitHistory(Map<Side, Map<Observation, Integer>> bySide, Map<Side, Set<Long>> moved) {
    /** Пустая история отдельной новой партии или старого формата. */
    public static final HabitHistory EMPTY = new HabitHistory(Map.of(), Map.of());

    /** Фиксирует вложенные карты; собственное действие не является наблюдением за соперником. */
    public HabitHistory {
        var copy = new EnumMap<Side, Map<Observation, Integer>>(Side.class);
        bySide.forEach((side, observations) -> {
            observations.forEach((event, count) -> {
                if (event.opponent() == side || count < 1) {
                    throw new IllegalArgumentException("Неверный счётчик наблюдений стороны");
                }
            });
            copy.put(side, Map.copyOf(observations));
        });
        bySide = Map.copyOf(copy);
        var orders = new EnumMap<Side, Set<Long>>(Side.class);
        moved.forEach((side, numbers) -> orders.put(side, Set.copyOf(numbers)));
        moved = Map.copyOf(orders);
    }

    /**
     * Выдаёт историю только одного наблюдателя.
     * @param side наблюдатель
     * @return неизменяемые наблюдения и их счётчики
     */
    public Map<Observation, Integer> of(Side side) {
        return bySide.getOrDefault(side, Map.of());
    }

    HabitHistory record(Observation event, Set<Side> active) {
        var copy = new EnumMap<Side, Map<Observation, Integer>>(Side.class);
        copy.putAll(bySide);
        // Карта открыта всем действующим цветам; показ анимации не участвует в записи.
        for (Side side : active) {
            if (side != event.opponent()) {
                var events = new HashMap<>(of(side));
                events.merge(event, 1, Math::addExact);
                copy.put(side, events);
            }
        }
        return new HabitHistory(copy, moved);
    }

    boolean containsMarch(Side side, long sequence) {
        return moved.getOrDefault(side, Set.of()).contains(sequence);
    }

    HabitHistory markMarch(Side side, long sequence, WorldSnapshot world) {
        if (world.orders().number(side, sequence).isEmpty()) {
            return this;
        }
        var orders = new EnumMap<Side, Set<Long>>(Side.class);
        orders.putAll(moved);
        var numbers = new HashSet<>(moved.getOrDefault(side, Set.of()));
        numbers.add(sequence);
        orders.put(side, numbers);
        return new HabitHistory(bySide, orders);
    }

    HabitHistory retain(WorldSnapshot world) {
        var orders = new EnumMap<Side, Set<Long>>(Side.class);
        moved.forEach((side, numbers) -> {
            var remaining = numbers.stream().filter(number -> world.orders().number(side, number).isPresent())
                    .collect(Collectors.toUnmodifiableSet());
            if (!remaining.isEmpty()) {
                orders.put(side, remaining);
            }
        });
        return orders.equals(moved) ? this : new HabitHistory(bySide, orders);
    }

    void validate(int round, WorldSnapshot world) {
        moved.forEach((side, numbers) -> numbers.forEach(number -> {
            if (number < 1 || world.orders().number(side, number).isEmpty()) {
                throw new IllegalArgumentException("Учтённое движение неизвестного приказа");
            }
        }));
        bySide.values().forEach(events -> events.keySet().forEach(event -> {
            if (event.round() > round) {
                throw new IllegalArgumentException("Наблюдение из будущего раунда");
            }
        }));
    }
}
