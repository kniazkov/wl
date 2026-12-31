package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.GroundRoots;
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
import com.kniazkov.war.ui.map.vector.river.RiverLandscape;
import com.kniazkov.war.ui.map.vector.swamp.SwampLandscape;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.forest.ForestFootprint;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/** Новый грунт и рельеф, а также ещё не перенесённые рисунки из общего классического художника. */
final class ClassicScene implements ScenePainter {
    private final ClassicBackground classic;
    private final VectorScene scene;
    private final HillProjector hills;
    private final MountainRenderer mountains;
    private final RiverLandscape water;
    private final SwampLandscape swamp;

    private ClassicScene(ClassicBackground classic, VectorScene scene) {
        this.classic = classic;
        this.scene = scene;
        var field = new HillField(classic.geometry());
        hills = field.bumpCount() == 0 ? null : new HillProjector(field);
        var peaks = new MountainTerrain(classic.geometry(), classic.roads());
        mountains = peaks.peakCount() == 0 ? null : new MountainRenderer(peaks);
        water = new RiverLandscape(classic.geometry());
        swamp = classic.geometry().hasTerrain(Terrain.SWAMP) ? new SwampLandscape(classic.geometry(), water) : null;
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
        var rooted = drawSurface(pen, geometry, area, figures);
        drawMountains(pen, area);
        // Сухая опора не обрезает выступ скалы, крону или тень над водой.
        // Здания и армии Landscape рисует поверх готового фона.
        ForestPainter.draw(pen, area, rooted);
    }

    // Отдельная фаза принятого макета: грунт, холмы, вода/река,
    // переправа и дороги. Возвращает те же сухие опоры для foreground.
    List<VectorFigure> drawSurface(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area,
                                   List<VectorFigure> figures) {
        boolean wet = water.nearWater(area);
        if (wet) {
            // Неровная сухая часть исходной водной клетки тоже имеет
            // непрозрачный грунт; прежние плитки WATER/RIVER не рисуем.
            pen.setColor(MeadowGround.BASE);
            pen.fill(new Rectangle2D.Double(0, 0, geometry.size(), geometry.size()));
        }
        MeadowGround.draw(pen, geometry, area, figures);
        var rooted = plants(pen, geometry, area, figures, wet);
        drawHills(pen, area);
        if (swamp != null) {
            // Материал и мелкие фигуры принадлежат сухому грунту до водной поверхности.
            swamp.drawMaterial(pen, area);
            swamp.drawMicro(pen, area);
        }
        if (wet) {
            drawWater(pen, geometry, area);
        } else {
            drawTufts(pen, area);
            draw(classic, pen, area, geometry.size());
        }
        return rooted;
    }

    private List<VectorFigure> plants(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area,
                                      List<VectorFigure> figures, boolean wet) {
        if (!wet) {
            GrassField.draw(pen, geometry, area);
            MeadowGroups.draw(pen, figures);
            return figures;
        }
        var roots = water.roots(area);
        GrassField.draw(pen, geometry, area, roots);
        // Поле не переживает эту фазу. Отбор корня не обрезает видимую крону
        // или тень; порядок оставшихся фигур является исходным глобальным.
        var rooted = figures.stream().filter(f -> dry(f, roots)).toList();
        MeadowGroups.draw(pen, rooted);
        return rooted;
    }

    private static boolean dry(VectorFigure figure, GroundRoots roots) {
        if (figure.layer() == FigureLayer.FOREST) {
            var base = ForestFootprint.base(figure.x(), figure.y(), figure.scale());
            if (!roots.dry(figure.x(), figure.y())) {
                return false;
            }
            // Проверяем и полную опору ствола по всем ближайшим отсчётам.
            int cell = RasterScale.CELL_PIXELS;
            for (int y = (int) Math.round(base.top() * cell); y <= Math.round(base.bottom() * cell); y++) {
                for (int x = (int) Math.round(base.left() * cell); x <= Math.round(base.right() * cell); x++) {
                    if (!roots.dry((double) x / cell, (double) y / cell)) {
                        return false;
                    }
                }
            }
        } else if (figure.layer() == FigureLayer.MEADOW) {
            return roots.dry(figure.x(), figure.y());
        }
        return true;
    }

    private void drawWater(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area) {
        var visible = visible(area, geometry.size());
        var before = (Graphics2D) pen.create();
        try {
            before.scale(1.0 / Camera.TILE, 1.0 / Camera.TILE);
            classic.otherTerrain(before, visible);
        } finally {
            before.dispose();
        }
        // Единая поверхность не требует выреза устья/клетки старой реки.
        // Старый настил и дорожные штрихи идут после воды, до foreground.
        water.draw(pen, area);
        // Сухие корни рогоза могут дать выступ над водой; переправа и дороги
        // остаются выше растений, а горные грани и кроны — выше всего грунта.
        drawTufts(pen, area);
        var after = (Graphics2D) pen.create();
        try {
            after.scale(1.0 / Camera.TILE, 1.0 / Camera.TILE);
            classic.bridges(after, visible);
            classic.roadFeatures(after, visible);
        } finally {
            after.dispose();
        }
    }

    private void drawTufts(Graphics2D pen, WorldBounds area) {
        if (swamp != null) {
            swamp.drawTufts(pen, area);
        }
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
        long coast = water.nearWater(area) ? water.scratchBytes(padded, area) : 0;
        long marsh = swamp == null ? 0 : swamp.scratchBytes(area);
        return Math.max(Math.max(relief, forest), Math.max(coast, marsh));
    }

    long waterAndSwampBytes() {
        return water.bytes() + (swamp == null ? 0 : swamp.bytes());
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

    private static Rectangle visible(WorldBounds area, int size) {
        int x = Math.clamp((int) Math.floor(area.left()), 0, size);
        int y = Math.clamp((int) Math.floor(area.top()), 0, size);
        int right = Math.clamp((int) Math.ceil(area.right()), 0, size);
        int bottom = Math.clamp((int) Math.ceil(area.bottom()), 0, size);
        return new Rectangle(x, y, right - x, bottom - y);
    }

    private static void draw(ClassicBackground classic, Graphics2D pen, WorldBounds area, int size) {
        var g = (Graphics2D) pen.create();
        try {
            // Растеризатор работает в клетках, старый художник в логических пикселях.
            g.scale(1.0 / Camera.TILE, 1.0 / Camera.TILE);
            var visible = visible(area, size);
            classic.terrain(g, visible, false);
            classic.features(g, visible);
        } finally {
            g.dispose();
        }
    }
}
