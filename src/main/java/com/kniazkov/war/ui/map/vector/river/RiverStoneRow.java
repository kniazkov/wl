package com.kniazkov.war.ui.map.vector.river;

import java.util.function.Consumer;

/** Стабильная сортировка единственного мирового ряда без массива фигур карты. */
final class RiverStoneRow {
    private static final int STRIDE = 5;
    private final double[] data;
    private int count;

    RiverStoneRow(int width) {
        data = new double[Math.multiplyExact(width, STRIDE)];
    }

    static long bytes(int width) {
        return (long) width * STRIDE * Double.BYTES;
    }

    void add(RiverStoneCandidate stone) {
        int index = count * STRIDE;
        if (index == data.length) {
            throw new IllegalStateException("Превышена ширина ряда речных камней");
        }
        // Jitter в [-.5,.5): следующие мировые ряды не пересекаются.
        // Вход идёт по x, при равенстве y сохраняем этот порядок.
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

    void drain(int row, Consumer<RiverStoneCandidate> receiver) {
        for (int i = 0; i < count * STRIDE; i += STRIDE) {
            RiverCancellation.check();
            receiver.accept(new RiverStoneCandidate((int) data[i], row, data[i + 1],
                    data[i + 2], data[i + 3], data[i + 4]));
        }
        count = 0;
    }
}
