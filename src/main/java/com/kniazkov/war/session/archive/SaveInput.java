package com.kniazkov.war.session.archive;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Читает проверенный блок в памяти. Размеры из файла не используются для выделения буферов. */
final class SaveInput extends DataInputStream {
    static final int CELLS = 256 * 256;
    static final int UNITS = CELLS * 8;

    SaveInput(ByteArrayInputStream bytes) {
        super(bytes);
    }

    void checkEnd() throws IOException {
        if (available() != 0) {
            throw new IOException("Лишние данные в записи");
        }
    }

    boolean flag() throws IOException {
        return switch (readUnsignedByte()) {
            case 0 -> false;
            case 1 -> true;
            default -> throw new IOException("Неверное значение признака");
        };
    }

    Cell cell() throws IOException {
        return new Cell(readUnsignedByte(), readUnsignedByte());
    }

    <T extends Enum<T>> T code(Class<T> type) throws IOException {
        return Enum.valueOf(type, readUTF());
    }

    Owner owner() throws IOException {
        String name = readUTF();
        return "NEUTRAL".equals(name) ? Owner.NEUTRAL : Side.valueOf(name);
    }

    UnitType type(GameRules rules) throws IOException {
        return rules.units().byCode(readUTF());
    }

    UnitId id() throws IOException {
        return new UnitId(readLong());
    }

    <T> Optional<T> optional(Field<T> reader) throws IOException {
        return flag() ? Optional.of(reader.read()) : Optional.empty();
    }

    private int count(int limit) throws IOException {
        int count = readInt();
        if (count < 0 || count > limit || count > available()) {
            throw new IOException("Неверное число элементов " + count);
        }
        return count;
    }

    <T> List<T> list(int limit, Field<T> reader) throws IOException {
        int size = count(limit);
        var values = new ArrayList<T>();
        for (int index = 0; index < size; index++) {
            values.add(reader.read());
        }
        return values;
    }

    <T> Set<T> set(int limit, Field<T> reader) throws IOException {
        var items = list(limit, reader);
        var result = Set.copyOf(items);
        if (result.size() != items.size()) {
            throw new IOException("Повтор значения в множестве");
        }
        return result;
    }

    <K, V> Map<K, V> map(int limit, Field<K> key, Field<V> value) throws IOException {
        int size = count(limit);
        var entries = new HashMap<K, V>();
        for (int index = 0; index < size; index++) {
            if (entries.put(key.read(), value.read()) != null) {
                throw new IOException("Повтор ключа в записи");
            }
        }
        return entries;
    }

    <T> Map<Side, T> sides(Field<T> reader) throws IOException {
        return map(Side.values().length, () -> code(Side.class), reader);
    }

    /** Чтение одного значения указанного типа. */
    @FunctionalInterface
    interface Field<T> {
        T read() throws IOException;
    }
}
