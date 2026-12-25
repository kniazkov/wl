package com.kniazkov.war.session.archive;

import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.GameState;
import java.io.IOException;

/** Связывает позицию с единственным неизменяемым файлом её партии. */
record PositionCodec(long number, MapData data, int stamp) {
    byte[] encode(PositionHeader header, String version, GameSnapshot game) throws IOException {
        return BinaryFile.POSITION.encode(number, data.rules(), version, header.format(), out -> {
            header.write(out);
            new WorldCodec(data).write(out, game.world());
            new RoundCodec(data).write(out, game);
        });
    }

    GameState restore(SaveInput in, PositionHeader header, int format) throws IOException {
        var world = new WorldCodec(data).read(in);
        var game = new RoundCodec(data).read(in, world, header.turn(), header.human(), format);
        in.checkEnd();
        if (game.observing() != header.observing()) {
            throw new IOException("Режим наблюдения не соответствует позиции");
        }
        return GameState.restore(data.map(), game);
    }

    static void checkMap(long number, byte[] map, GameRules rules, PositionHeader header) throws IOException {
        BinaryFile.MAP.decode(number, map, (in, original, version, format) -> {
            checkPair(map, rules, original, header, in.readInt());
            return null;
        });
    }

    static PositionCodec load(long number, byte[] map, GameRules rules, PositionHeader header) throws IOException {
        return BinaryFile.MAP.decode(number, map, (in, original, version, format) -> {
            var data = MapCodec.read(in, original);
            checkPair(map, rules, original, header, data.map().size());
            in.checkEnd();
            return new PositionCodec(number, data, header.mapStamp());
        });
    }

    private static void checkPair(byte[] map, GameRules rules, GameRules original, PositionHeader header,
                                  int size) throws IOException {
        if (rules != original || header.mapStamp() != BinaryFile.stamp(map) || header.size() != size) {
            throw new IOException("Карта и позиция относятся к разным партиям");
        }
    }
}
