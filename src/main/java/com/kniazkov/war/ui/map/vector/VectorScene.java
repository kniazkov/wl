package com.kniazkov.war.ui.map.vector;

import com.kniazkov.war.core.map.Cell;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** Неизменяемое описание фона одной карты, не содержит растра или игровой позиции. */
public final class VectorScene {
    private final LandscapeGeometry geometry;
    private final List<VectorFigure> figures;
    private final FigureIndex index;

    /**
     * Фиксирует фигуры в глобальном порядке и индексирует полные области рисунка.
     * @param geometry общие географические слои, разделяемые рисующими слоями
     * @param figures готовые параметры фигур, порядок входа не важен
     */
    public VectorScene(LandscapeGeometry geometry, List<VectorFigure> figures) {
        this.geometry = Objects.requireNonNull(geometry, "geometry");
        this.figures = figures.stream().sorted(VectorFigure.ORDER).toList();
        var identities = new HashSet<Identity>();
        for (var figure : this.figures) {
            if (!geometry.contains(figure.owner())
                    || !identities.add(new Identity(figure.layer(), figure.owner(), figure.ordinal()))) {
                throw new IllegalArgumentException("Недопустимый владелец или повтор векторной фигуры");
            }
        }
        index = new FigureIndex(geometry.size(), this.figures);
    }

    /** {@return географическая основа этой сцены} */
    public LandscapeGeometry geometry() {
        return geometry;
    }

    /** {@return неизменяемый список всех параметров в порядке рисунка} */
    public List<VectorFigure> figures() {
        return figures;
    }

    /**
     * Выбирает каждую пересекающую область фигуру один раз, в том же порядке,
     * даже если её точка установки или клетка-владелец находится вне области.
     * @param area область в мировых клеточных единицах
     * @return неизменяемая выборка полных фигур
     */
    public List<VectorFigure> query(WorldBounds area) {
        return index.query(Objects.requireNonNull(area, "area"));
    }

    /**
     * Проверяет необходимость фазы художника без выделения и сортировки списка фигур.
     * @param area рабочая область
     * @param layer интересующий слой
     * @return пересекается ли полная область какой-либо фигуры слоя с рабочей областью
     */
    public boolean contains(WorldBounds area, FigureLayer layer) {
        return index.contains(Objects.requireNonNull(area, "area"), Objects.requireNonNull(layer, "layer"));
    }

    /** {@return число ссылок на фигуры в пространственном индексе, включая широкие фигуры} */
    public long indexedReferences() {
        return index.memberships();
    }

    private record Identity(FigureLayer layer, Cell owner, int ordinal) {
    }
}
