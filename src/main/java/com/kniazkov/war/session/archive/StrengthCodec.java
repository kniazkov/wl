package com.kniazkov.war.session.archive;

import com.kniazkov.war.core.view.strength.RoundStrength;
import com.kniazkov.war.core.view.strength.SideScore;
import com.kniazkov.war.engine.turn.StrengthHistory;
import java.io.IOException;
import java.util.Comparator;
import java.util.HashMap;

/** Двоичная история начальных оценок, отдельно для каждого наблюдателя. */
final class StrengthCodec {
    private StrengthCodec() {
    }

    static void write(SaveOutput out, StrengthHistory history) throws IOException {
        out.sides(history.bySide(), rounds -> out.map(rounds, Comparator.naturalOrder(), out::writeInt,
                snapshot -> out.sides(snapshot.sides(), value -> {
                    out.writeDouble(value.army());
                    out.writeDouble(value.castles());
                    out.writeDouble(value.knights());
                })));
    }

    static StrengthHistory read(SaveInput in, int format) throws IOException {
        if (format < 6) {
            return StrengthHistory.EMPTY;
        }
        // Номер раунда храним только один раз; при чтении создаём оценку с этим же ключом.
        return new StrengthHistory(in.sides(() -> {
            var rounds = in.map(StrengthHistory.LIMIT, in::readInt,
                    () -> in.sides(() -> new SideScore(in.readDouble(), in.readDouble(), in.readDouble())));
            var result = new HashMap<Integer, RoundStrength>();
            rounds.forEach((round, sides) -> result.put(round, new RoundStrength(round, sides)));
            return result;
        }));
    }
}
