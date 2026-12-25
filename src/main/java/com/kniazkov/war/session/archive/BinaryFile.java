package com.kniazkov.war.session.archive;

import com.kniazkov.war.core.rules.GameRules;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.zip.CRC32C;
import java.util.zip.CheckedOutputStream;

/** Заголовок и проверка целостности. Файлы имеют разные сигнатуры и пределы размера. */
enum BinaryFile {
    MAP(0x574C4D50, 1, 8 * 1024 * 1024),
    POSITION(0x574C5053, 4, 64 * 1024 * 1024);

    private final int latest;
    private final int magic;
    private final int limit;

    BinaryFile(int magic, int latest, int limit) {
        this.latest = latest;
        this.magic = magic;
        this.limit = limit;
    }

    int limit() {
        return limit;
    }

    byte[] encode(long number, GameRules rules, String version, int format, SaveOutput.Field<SaveOutput> body)
            throws IOException {
        if (format < 1 || format > latest) {
            throw new IllegalArgumentException("Неверная версия формата для записи " + format);
        }
        var bytes = new ByteArrayOutputStream();
        var checksum = new CRC32C();
        try (var out = new SaveOutput(new CheckedOutputStream(bytes, checksum))) {
            out.writeInt(magic);
            out.writeInt(format);
            out.writeInt(rules.version());
            out.writeLong(number);
            out.writeUTF(version);
            body.write(out);
            out.writeInt((int) checksum.getValue());
        }
        if (bytes.size() > limit) {
            throw new IOException("Превышен размер файла " + name());
        }
        return bytes.toByteArray();
    }

    <T> T decode(long number, byte[] bytes, Body<T> reader) throws IOException {
        int length = verifiedSize(bytes);
        try (var in = new SaveInput(new ByteArrayInputStream(bytes, 0, length))) {
            if (in.readInt() != magic) {
                throw new IOException("Неверный вид файла");
            }
            int format = in.readInt();
            int rules = in.readInt();
            if (in.readLong() != number) {
                throw new IOException("Файл другой партии");
            }
            String version = in.readUTF();
            return reader.read(in, supportedRules(version, format, rules), version, format);
        } catch (RuntimeException invalid) {
            throw new IOException("Некорректное содержимое файла " + name(), invalid);
        }
    }

    private GameRules supportedRules(String version, int format, int rules) throws UnsupportedSaveException {
        if (format < 1 || format > latest) {
            throw new UnsupportedSaveException(version, format, rules);
        }
        try {
            return GameRules.forVersion(rules);
        } catch (IllegalArgumentException unknown) {
            throw new UnsupportedSaveException(version, format, rules, unknown);
        }
    }

    private int verifiedSize(byte[] bytes) throws IOException {
        int length = bytes.length - Integer.BYTES;
        if (length < 0 || bytes.length > limit) {
            throw new IOException("Неверный размер файла " + name());
        }
        var checksum = new CRC32C();
        checksum.update(bytes, 0, length);
        if ((int) checksum.getValue() != stamp(bytes)) {
            throw new IOException("Повреждён файл " + name());
        }
        return length;
    }

    static int stamp(byte[] bytes) {
        return ByteBuffer.wrap(bytes).getInt(bytes.length - Integer.BYTES);
    }

    /** Разбор тела после проверки номера, версии и контрольной суммы. */
    @FunctionalInterface
    interface Body<T> {
        T read(SaveInput in, GameRules rules, String version, int format) throws IOException;
    }
}
