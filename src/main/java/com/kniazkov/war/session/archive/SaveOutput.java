package com.kniazkov.war.session.archive;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Collection;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Общие поля двух двоичных файлов. Порядок обхода множеств и словарей фиксирован. */
final class SaveOutput extends DataOutputStream {
    SaveOutput(OutputStream target) {
        super(target);
    }

    void cell(Cell cell) throws IOException {
        if ((cell.x() | cell.y()) >>> 8 != 0) {
            throw new IOException("Клетка вне диапазона координат " + cell);
        }
        writeByte(cell.x());
        writeByte(cell.y());
    }

    void code(Enum<?> value) throws IOException {
        writeUTF(value.name());
    }

    void owner(Owner owner) throws IOException {
        writeUTF(owner instanceof Side side ? side.name() : "NEUTRAL");
    }

    void type(UnitType unit) throws IOException {
        writeUTF(unit.code());
    }

    void id(UnitId id) throws IOException {
        writeLong(id.value());
    }

    <T> void optional(Optional<T> value, Field<T> writer) throws IOException {
        writeBoolean(value.isPresent());
        if (value.isPresent()) {
            writer.write(value.orElseThrow());
        }
    }

    <T> void list(Collection<T> values, Field<T> writer) throws IOException {
        writeInt(values.size());
        for (T value : values) {
            writer.write(value);
        }
    }

    <T> void set(Set<T> values, Comparator<T> order, Field<T> writer) throws IOException {
        list(values.stream().sorted(order).toList(), writer);
    }

    <K, V> void map(Map<K, V> entries, Comparator<K> order, Field<K> key, Field<V> value) throws IOException {
        set(entries.keySet(), order, item -> {
            key.write(item);
            value.write(entries.get(item));
        });
    }

    <T> void sides(Map<Side, T> entries, Field<T> writer) throws IOException {
        map(entries, Comparator.naturalOrder(), this::code, writer);
    }

    /** Запись одного значения указанного типа. */
    @FunctionalInterface
    interface Field<T> {
        void write(T value) throws IOException;
    }
}
