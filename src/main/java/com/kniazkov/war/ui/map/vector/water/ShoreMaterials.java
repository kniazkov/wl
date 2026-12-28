package com.kniazkov.war.ui.map.vector.water;

import java.util.Objects;

/** Неизменяемый чистый вычислитель материалов ограниченного берегового региона. */
public final class ShoreMaterials {
    private final Shoreline line;
    private final ShoreField shore;

    ShoreMaterials(Shoreline line, ShoreField shore) {
        this.line = line;
        this.shore = shore;
    }

    /** {@return согласованное знаковое поле с исходными весами рельефа} */
    public ShoreField shore() {
        return shore;
    }

    /**
     * Вычисляет один Float32 отсчёт без выделения массива материала.
     * @param material материал
     * @param x глобальная логическая колонка
     * @param y глобальная логическая строка
     * @return конечный отсчёт
     */
    public float value(ShoreMaterial material, int x, int y) {
        Objects.requireNonNull(material);
        // Монотонное Float32 округление: строго меньший порог означает,
        // что исходный double также меньше. При равенстве вычисляем точно.
        if (material.outside(shore.distance(x, y))) {
            return 0;
        }
        return value(material, x, y, line.precise(shore.base(), x, y));
    }

    float value(ShoreMaterial material, int x, int y, double distance) {
        var base = shore.base();
        var point = new ShoreMaterialPoint(line.innerX(x) + ShoreSource.GUARD,
                line.innerY(y) + ShoreSource.GUARD, distance, base.stone(x, y), base.wood(x, y), base.hill(x, y));
        return material.value(point, line.noise());
    }

    /**
     * Создаёт один региональный рабочий буфер для последовательных уровней материалов.
     * Его не следует разделять между независимыми работниками.
     * @return локальный буфер
     */
    public ShoreMaterialWorkspace workspace() {
        return new ShoreMaterialWorkspace(this);
    }

    /**
     * Максимум фаз исходного поля, уточнения и одного массива материала.
     * Внешние растры и контуры учитывает вызывающий художник отдельно.
     * @param plan ограниченная область
     * @return полезная нагрузка в байтах
     */
    public static long scratchBytes(ShorePlan plan) {
        return Math.max(Shoreline.scratchBytes(plan), 24L * plan.width() * plan.height());
    }
}
