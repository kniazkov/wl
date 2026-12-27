package com.kniazkov.war.ui.map.vector;

import com.kniazkov.war.core.map.Cell;
import java.util.Comparator;
import java.util.Objects;

/**
 * Параметры экземпляра повторно используемого образца. Сам образец хранится рисующим слоем.
 * @param layer слой и порядок его рисования
 * @param owner клетка-владелец фигуры, не обязательно внутри видимого прямоугольника
 * @param ordinal уникальный номер фигуры данного слоя у владельца
 * @param sample номер общего образца данного слоя
 * @param x абсцисса точки установки в клеточных единицах
 * @param y ордината точки установки в клеточных единицах
 * @param depth глубина для порядка внутри слоя
 * @param scale положительный масштаб образца
 * @param rotation угол в радианах
 * @param bounds полная область уже преобразованного рисунка, включая тень, выступы и штрихи
 */
public record VectorFigure(FigureLayer layer, Cell owner, int ordinal, int sample, double x, double y,
                           double depth, double scale, double rotation, WorldBounds bounds) {
    /** Один глобальный порядок, одинаковый для соседних областей и полного изображения. */
    public static final Comparator<VectorFigure> ORDER = Comparator.comparing(VectorFigure::layer)
            .thenComparingDouble(VectorFigure::depth).thenComparing(VectorFigure::owner, Cell.ROW_ORDER)
            .thenComparingInt(VectorFigure::ordinal);

    /** Проверяет конечные параметры и непустую полную область. */
    public VectorFigure {
        Objects.requireNonNull(layer, "layer");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(bounds, "bounds");
        if (ordinal < 0 || sample < 0 || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(depth)
                || !Double.isFinite(scale) || scale <= 0 || !Double.isFinite(rotation) || bounds.empty()) {
            throw new IllegalArgumentException("Недопустимые параметры векторной фигуры");
        }
    }
}
