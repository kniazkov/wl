package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.side.Side;
import java.util.Arrays;
import java.util.Map;

/**
 * Последний выданный номер приказа каждой стороны. Счётчики остаются в снимке даже при пустых очередях.
 * Массив копируется только при назначении нового приказа.
 */
final class OrderCounters {
    static final OrderCounters EMPTY = new OrderCounters();

    private final long[] last;

    private OrderCounters() {
        last = new long[Side.values().length];
    }

    OrderCounters(Map<Side, Long> counters) {
        this();
        for (Side side : Side.values()) {
            long sequence = counters.getOrDefault(side, -1L);
            if (sequence < 0) {
                throw new IllegalArgumentException("Неверный счётчик приказов " + side);
            }
            last[side.ordinal()] = sequence;
        }
    }

    private OrderCounters(OrderCounters previous, Side side) {
        last = previous.last.clone();
        int index = side.ordinal();
        last[index] = Math.incrementExact(last[index]);
    }

    long last(Side side) {
        return last[side.ordinal()];
    }

    OrderCounters next(Side side) {
        return new OrderCounters(this, side);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof OrderCounters that && Arrays.equals(last, that.last);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(last);
    }
}
