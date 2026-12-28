package com.kniazkov.war.ui.map;

import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.forest.ForestPainter;
import com.kniazkov.war.ui.map.vector.forest.ForestPlanting;
import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.ScenePainter;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import java.util.List;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGround;
import com.kniazkov.war.ui.map.vector.meadow.GrassField;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGroups;
import com.kniazkov.war.ui.map.vector.hill.HillField;
import com.kniazkov.war.ui.map.vector.hill.HillProjector;
import com.kniazkov.war.ui.map.vector.hill.HillContours;
import com.kniazkov.war.ui.map.vector.mountain.MountainRenderer;
import com.kniazkov.war.ui.map.vector.mountain.MountainTerrain;
import java.util.ArrayList;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/** Новый грунт и рельеф, а также ещё не перенесённые рисунки из общего классического художника. */
final class ClassicScene implements ScenePainter {
    private final ClassicBackground classic;
    private final VectorScene scene;
    private final HillProjector hills;
    private final MountainRenderer mountains;

    private ClassicScene(ClassicBackground classic, VectorScene scene) {
        this.classic = classic;
        this.scene = scene;
        var field = new HillField(classic.geometry());
        hills = field.bumpCount() == 0 ? null : new HillProjector(field);
        var peaks = new MountainTerrain(classic.geometry(), classic.roads());
        mountains = peaks.peakCount() == 0 ? null : new MountainRenderer(peaks);
    }

    static PreparedRaster prepare(ClassicBackground classic) {
        // Описание сцены подготавливается работником. Существующая география карты неизменяема.
        var figures = new ArrayList<>(MeadowGround.figures(classic.geometry()));
        figures.addAll(MeadowGroups.figures(classic.geometry()));
        figures.addAll(ForestPlanting.figures(classic.geometry(), classic.roads()));
        var scene = new VectorScene(classic.geometry(), figures);
        return new PreparedRaster(scene, new ClassicScene(classic, scene), RasterPadding.DEFAULT);
    }

    @Override
    public void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
        MeadowGround.draw(pen, geometry, area, figures);
        GrassField.draw(pen, geometry, area);
        MeadowGroups.draw(pen, figures);
        drawHills(pen, area);
        // Вода, берега и настоящая дорога лежат под передними
        // склонами. Маска гор сохраняет проход и площадки, но допускает
        // частичное укрытие дороги; игровые отметки рисует Landscape после фона.
        draw(classic, pen, area, geometry.size());
        drawMountains(pen, area);
        // Крона не обязана находиться внутри наземной клетки. Лес остаётся
        // видимым даже в долине; здания и армии Landscape рисует поверх фона.
        ForestPainter.draw(pen, area, figures);
    }

    private void drawHills(Graphics2D pen, WorldBounds area) {
        if (hills != null) {
            var plan = hills.plan(area);
            if (hills.mayShade(plan)) {
                HillContours.draw(pen, hills.project(plan));
            }
        }
    }

    private void drawMountains(Graphics2D pen, WorldBounds area) {
        if (mountains != null) {
            var plan = mountains.plan(area);
            if (mountains.mayDraw(plan)) {
                mountains.draw(pen, plan);
            }
        }
    }

    @Override
    public long scratchBytes(DeviceBounds padded, WorldBounds area) {
        // Поля обеих светотеней существуют только в своих отдельных вызовах.
        // Растеризатор добавляет padded/interior; резерв грунта оставляем
        // консервативно на весь вызов, как и до появления скал.
        long relief = Math.addExact(MeadowGround.scratchBytes(padded),
                Math.max(hillBytes(area), mountainBytes(area)));
        // Лес использует собственный рабочий массив после завершения рельефа.
        // Наличие полного выступа проверяем по тому же индексу, не по клетке.
        long forest = scene.contains(area, FigureLayer.FOREST) ? ForestPainter.scratchBytes(padded) : 0;
        return Math.max(relief, forest);
    }

    private long hillBytes(WorldBounds area) {
        if (hills != null) {
            var plan = hills.plan(area);
            if (hills.mayShade(plan)) {
                return Math.addExact(plan.pixelBytes(), HillContours.scratchBytes(plan));
            }
        }
        return 0;
    }

    private long mountainBytes(WorldBounds area) {
        if (mountains != null) {
            var plan = mountains.plan(area);
            if (mountains.mayDraw(plan)) {
                return mountains.scratchBytes(plan);
            }
        }
        return 0;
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
            var visible = new Rectangle(x, y, right - x, bottom - y);
            classic.terrain(g, visible, false);
            classic.features(g, visible);
        } finally {
            g.dispose();
        }
    }
}
