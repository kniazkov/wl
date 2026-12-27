package com.kniazkov.war.ui.map;

import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;

/** Начальное наполнение нового пути: ещё не перенесённые рисунки из общего классического художника. */
final class ClassicScene {
    private ClassicScene() {
    }

    static PreparedRaster prepare(ClassicBackground classic) {
        // Описание сцены подготавливается работником. Существующая география карты неизменяема.
        var scene = new VectorScene(classic.geometry(), List.of());
        return new PreparedRaster(scene, (pen, geometry, area, figures) ->
                draw(classic, pen, area, geometry.size()), RasterPadding.DEFAULT);
    }

    private static void draw(ClassicBackground classic, Graphics2D pen, WorldBounds area, int size) {
        int x = Math.clamp((int) Math.floor(area.left()), 0, size);
        int y = Math.clamp((int) Math.floor(area.top()), 0, size);
        int right = Math.clamp((int) Math.ceil(area.right()), 0, size);
        int bottom = Math.clamp((int) Math.ceil(area.bottom()), 0, size);
        var g = (Graphics2D) pen.create();
        try {
            // Растеризатор работает в клетках, старый художник в логических пикселях.
            g.scale(1.0 / Camera.TILE, 1.0 / Camera.TILE);
            classic.draw(g, new Rectangle(x, y, right - x, bottom - y));
        } finally {
            g.dispose();
        }
    }
}
