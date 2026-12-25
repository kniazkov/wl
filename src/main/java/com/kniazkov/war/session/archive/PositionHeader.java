package com.kniazkov.war.session.archive;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.view.SaveEntry;
import com.kniazkov.war.engine.turn.GameSnapshot;
import java.io.IOException;
import java.time.Instant;
import java.util.Optional;

/** Поля позиции, доступные до восстановления войск. В меню передаём только сводку. */
record PositionHeader(long sequence, Instant saved, int mapStamp, int size, Optional<Side> human,
                      TurnState turn, boolean observing) {
    PositionHeader {
        if (sequence < 1 || size != 64 && size != 128 && size != 256) {
            throw new IllegalArgumentException("Неверный номер записи или размер карты");
        }
        if (human.isEmpty() && !observing && turn.phase() != TurnPhase.CLOSED) {
            throw new IllegalArgumentException("Партия без человека должна открываться в режиме наблюдения");
        }
    }

    static PositionHeader of(long sequence, Instant saved, int stamp, int size, GameSnapshot game) {
        return new PositionHeader(sequence, saved, stamp, size, game.human(), game.turn(), game.observing());
    }

    /** Партии с человеком оставляем читаемыми для сборки с форматом 3. */
    int format() {
        return human.isPresent() ? 3 : 4;
    }

    void write(SaveOutput out) throws IOException {
        out.writeLong(sequence);
        out.writeLong(saved.toEpochMilli());
        out.writeInt(mapStamp);
        out.writeInt(size);
        if (human.isPresent()) {
            out.code(human.orElseThrow());
        } else {
            out.optional(human, out::code);
        }
        out.writeInt(turn.round());
        out.code(turn.phase());
        out.optional(turn.side(), out::code);
        out.writeBoolean(observing);
    }

    static PositionHeader read(SaveInput in, int format) throws IOException {
        long sequence = in.readLong();
        var saved = Instant.ofEpochMilli(in.readLong());
        int stamp = in.readInt();
        int size = in.readInt();
        var human = format < 4 ? Optional.of(in.code(Side.class)) : in.optional(() -> in.code(Side.class));
        var turn = new TurnState(in.readInt(), in.code(TurnPhase.class), in.optional(() -> in.code(Side.class)));
        return new PositionHeader(sequence, saved, stamp, size, human, turn, in.flag());
    }

    SaveEntry.Details details() {
        var stage = stage();
        var active = stage == SaveEntry.Stage.TURN ? turn.side() : Optional.<Side>empty();
        return new SaveEntry.Details(sequence, saved, human, size, turn.round(), stage, active);
    }

    private SaveEntry.Stage stage() {
        if (turn.phase().terminal() || turn.phase() == TurnPhase.OBSERVATION_DECISION) {
            return SaveEntry.Stage.RESULT;
        }
        if (observing) {
            return SaveEntry.Stage.OBSERVING;
        }
        return switch (turn.phase()) {
            case ORDERS, CASTLE_PRODUCTION, PICKUP, RUINS_REWARD -> SaveEntry.Stage.TURN;
            default -> SaveEntry.Stage.ROUND_START;
        };
    }
}
