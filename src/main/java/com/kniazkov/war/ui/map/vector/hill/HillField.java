package com.kniazkov.war.ui.map.vector.hill;

import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.List;

/**
 * Неизменяемое мировое поле высот версии «Холмы 70%»: упакованный локальный индекс,
 * параметры бугров и отрогов. Не содержит растров, проекции, правил или состояния партии.
 */
public final class HillField {
    private final HillMask mask;
    private final List<HillBump> bumps;
    private final HillIndex index;
    private final double maxSupport;

    /**
     * Единожды строит поле из географии мира; искусственные края продолжены на две клетки.
     * @param geometry неизменяемая география
     */
    public HillField(LandscapeGeometry geometry) {
        this(new HillMask(geometry));
    }

    HillField(HillMask mask) {
        this.mask = mask;
        bumps = HillRelief.build(mask);
        index = new HillIndex(mask, bumps);
        maxSupport = bumps.stream().mapToDouble(HillBump::margin).max().orElse(0);
    }

    /** {@return горизонтальный размер поля в клетках} */
    public int width() {
        return mask.width();
    }

    /** {@return вертикальный размер поля в клетках} */
    public int height() {
        return mask.height();
    }

    /**
     * Исходный признак холма, с точным продолжением крайней клетки за пределами игрового поля.
     * @param x колонка
     * @param y строка
     * @return HILLS исходной клетки
     */
    public boolean hill(int x, int y) {
        return mask.hill(x, y);
    }

    /**
     * Высота в логических пикселях. Координаты также выражены в логических пикселях (36 на клетку).
     * Положение корзины определяется до искажения; снаружи берётся крайняя корзина.
     * @param x мировая абсцисса
     * @param y мировая ордината
     * @return объединённая высота по корню из суммы квадратов
     */
    public double elevation(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("Неконечная координата поля высот");
        }
        if (bumps.isEmpty()) {
            return 0;
        }
        int cell = index.bucket(x, y);
        double u = x + 1.4 * Math.sin(y * 0.075 + x * 0.046) + 0.64 * Math.cos(y * 0.213 - x * 0.107);
        double v = y + 1.6 * Math.sin(x * 0.097 - y * 0.05) + 0.55 * Math.cos(y * 0.158 + x * 0.14);
        return Math.sqrt(index.squaredHeight(cell, u, v));
    }

    /** {@return доказанная верхняя граница высоты в логических пикселях} */
    public double maxHeight() {
        return index.maxHeight();
    }

    /**
     * {@return максимальный запас поддержки вокруг центра бугра в логических пикселях}
     * Индексный запас включает warp, поскольку r не больше 11.27 и
     * 3.25r+6 больше sqrt(12)r+2.15.
     */
    public double maxSupportRadius() {
        return maxSupport;
    }

    /** {@return число параметрических бугров и отрогов, без пиксельных объектов} */
    public int bumpCount() {
        return bumps.size();
    }

    /** {@return число ссылок в локальном индексе} */
    public int indexedReferences() {
        return index.referenceCount();
    }

    /** {@return наибольшее число бугров в одной локальной корзине} */
    public int maxBucketSize() {
        return index.maxBucketSize();
    }

    /** {@return объём примитивных полей без заголовков объектов и ссылок JVM} */
    public long payloadBytes() {
        return (long) width() * height() + 8L * 8 * bumps.size() + index.bytes();
    }

    List<HillBump> bumps() {
        return bumps;
    }
}
