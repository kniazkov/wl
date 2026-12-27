package com.kniazkov.war.ui.map.vector;

import java.util.Objects;
import java.util.function.Function;

/**
 * Источник новой карты; каждый открытый мир имеет отдельный экземпляр.
 * Фабрика получает вариант оформления и вызывается только работником.
 */
public final class RasterSource {
    private final int size;
    private final Function<String, PreparedRaster> factory;

    /**
     * Сохраняет фабрику, не вызывая её.
     * @param size размер карты в клетках
     * @param factory фоновая подготовка сцены и художника
     */
    public RasterSource(int size, Function<String, PreparedRaster> factory) {
        if (size < 1 || size > 256) {
            throw new IllegalArgumentException("Недопустимый размер карты");
        }
        this.size = size;
        this.factory = Objects.requireNonNull(factory, "factory");
    }

    /** {@return размер карты в клетках} */
    public int size() {
        return size;
    }

    PreparedRaster prepare(String variant) {
        var prepared = Objects.requireNonNull(factory.apply(variant), "prepared");
        if (size != prepared.scene().geometry().size()) {
            throw new IllegalArgumentException("Подготовлена сцена другой карты");
        }
        return prepared;
    }
}
