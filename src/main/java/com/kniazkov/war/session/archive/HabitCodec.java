package com.kniazkov.war.session.archive;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import com.kniazkov.war.core.view.habit.Observation;
import com.kniazkov.war.engine.turn.HabitHistory;
import java.io.IOException;
import java.util.Comparator;

/** Формат 5: реальные наблюдения с раундами и точными целыми счётчиками, без вычисленных весов. */
final class HabitCodec {
    private HabitCodec() {
    }

    static void write(SaveOutput out, HabitHistory habits) throws IOException {
        out.sides(habits.bySide(), events -> out.map(events, Observation.ORDER, event -> {
            out.code(event.opponent());
            out.code(event.action());
            out.code(event.context());
            out.writeInt(event.round());
        }, out::writeInt));
        out.sides(habits.moved(), numbers -> out.set(numbers, Comparator.naturalOrder(), out::writeLong));
    }

    static HabitHistory read(SaveInput in, int format) throws IOException {
        if (format < 5) {
            return HabitHistory.EMPTY;
        }
        var events = in.sides(() -> in.map(SaveInput.UNITS,
                () -> new Observation(in.code(Side.class), in.code(HabitAction.class),
                        in.code(HabitContext.class), in.readInt()), in::readInt));
        return new HabitHistory(events, in.sides(() -> in.set(SaveInput.UNITS, in::readLong)));
    }
}
