package com.kniazkov.war.ui.map;

import com.kniazkov.war.ui.map.vector.PreparedRaster;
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
import java.util.ArrayList;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/** Новый грунт и рельеф, а также ещё не перенесённые рисунки из общего классического художника. */
final class ClassicScene implements ScenePainter {
    private final ClassicBackground classic;
    private final HillProjector hills;

    private ClassicScene(ClassicBackground classic) {
        this.classic = classic;
        var field = new HillField(classic.geometry());
        hills = field.bumpCount() == 0 ? null : new HillProjector(field);
    }

    static PreparedRaster prepare(ClassicBackground classic) {
        // Описание сцены подготавливается работником. Существующая география карты неизменяема.
        var figures = new ArrayList<>(MeadowGround.figures(classic.geometry()));
        figures.addAll(MeadowGroups.figures(classic.geometry()));
        var scene = new VectorScene(classic.geometry(), figures);
        return new PreparedRaster(scene, new ClassicScene(classic), RasterPadding.DEFAULT);
    }

    @Override
    public void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
        MeadowGround.draw(pen, geometry, area, figures);
        GrassField.draw(pen, geometry, area);
        MeadowGroups.draw(pen, figures);
        // Светотень непрерывна на стыке HILLS/PLAIN. Другие плитки и общие
        // неподвижные объекты лежат выше; в будущем дороги смогут читать исходную Y.
        if (hills != null) {
            var plan = hills.plan(area);
            if (hills.mayShade(plan)) {
                HillContours.draw(pen, hills.project(plan));
            }
        }
        draw(classic, pen, area, geometry.size());
    }

    @Override
    public long scratchBytes(DeviceBounds padded, WorldBounds area) {
        long bytes = MeadowGround.scratchBytes(padded);
        if (hills != null) {
            var plan = hills.plan(area);
            if (hills.mayShade(plan)) {
                bytes = Math.addExact(bytes, Math.addExact(plan.pixelBytes(), HillContours.scratchBytes(plan)));
            }
        }
        return bytes;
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
