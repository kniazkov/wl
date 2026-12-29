package com.kniazkov.war.ui.map.vector.water;

import java.util.function.Consumer;

/** Один ограниченный ряд кандидатов; без объектов, удерживаемых между строками. */
final class StoneRow {
    private static final int STRIDE = 5;
    private final double[] data;
    private int count;

    StoneRow(int width) {
        data = new double[Math.multiplyExact(width, STRIDE)];
    }

    static long bytes(int width) {
        return (long) width * STRIDE * Double.BYTES;
    }

    void add(StoneCandidate stone) {
        int index = count * STRIDE;
        if (index == data.length) {
            throw new IllegalStateException("Превышена ширина ряда камней");
        }
        // Вход идёт по x. Сдвигаются только большие y, поэтому равные y
        // сохраняют исходный порядок владельцев. Jitter ±.5 не меняет ряд.
        while (index > 0 && data[index - STRIDE + 2] > stone.y()) {
            System.arraycopy(data, index - STRIDE, data, index, STRIDE);
            index -= STRIDE;
        }
        data[index] = stone.column();
        data[index + 1] = stone.x();
        data[index + 2] = stone.y();
        data[index + 3] = stone.radius();
        data[index + 4] = stone.distance();
        count++;
    }

    void drain(int row, Consumer<StoneCandidate> receiver) {
        for (int i = 0; i < count * STRIDE; i += STRIDE) {
            WaterTopology.checkpoint();
            receiver.accept(new StoneCandidate((int) data[i], row, data[i + 1],
                    data[i + 2], data[i + 3], data[i + 4]));
        }
        count = 0;
    }
}
