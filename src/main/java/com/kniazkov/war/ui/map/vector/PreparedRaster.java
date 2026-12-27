package com.kniazkov.war.ui.map.vector;

import java.util.Objects;

/**
 * Результат однократной фоновой подготовки векторного описания.
 * Художник неизменяем и допускает независимую растеризацию двумя работниками.
 * @param scene неизменяемая сцена
 * @param painter художник этой сцены
 * @param padding запас его растеризации
 */
public record PreparedRaster(VectorScene scene, ScenePainter painter, RasterPadding padding) {
    /** Проверяет обязательные части. */
    public PreparedRaster {
        Objects.requireNonNull(scene, "scene");
        Objects.requireNonNull(painter, "painter");
        Objects.requireNonNull(padding, "padding");
    }

    BlockRasterizer rasterizer() {
        return new BlockRasterizer(scene, painter, padding);
    }
}
