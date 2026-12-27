package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

/** Непрерывная основа луга: крупные градиенты и средние неровные пятна из meadow.html. */
public final class MeadowGround {
    /** Базовый цвет утверждённого макета. */
    public static final Color BASE = new Color(0x70A649);

    private MeadowGround() {
    }

    /**
     * Подготавливает компактные мировые экземпляры общих образцов, не растровый мир.
     * @param geometry неизменяемая география карты
     * @return фигуры для единого пространственного индекса
     */
    public static List<VectorFigure> figures(LandscapeGeometry geometry) {
        var result = new ArrayList<VectorFigure>();
        for (int y = 0; y < geometry.size(); y++) {
            checkpoint();
            for (int x = 0; x < geometry.size(); x++) {
                var owner = new Cell(x, y);
                if (geometry.terrain(owner) == Terrain.PLAIN) {
                    add(geometry, owner, result);
                }
            }
        }
        return List.copyOf(result);
    }

    private static void add(LandscapeGeometry geometry, Cell owner, List<VectorFigure> result) {
        for (var kind : PatchKind.values()) {
            var random = new MeadowRandom(geometry.variation(owner, FigureLayer.GROUND, kind.ordinal(), 0));
            int count = kind.count(random);
            for (int i = 0; i < count; i++) {
                result.add(figure(geometry, owner, kind, i));
            }
        }
    }

    private static VectorFigure figure(LandscapeGeometry geometry, Cell owner, PatchKind kind, int i) {
        var random = new MeadowRandom(geometry.variation(owner, FigureLayer.GROUND, kind.ordinal(), i + 1));
        int sample = PatchCatalog.id(kind, random);
        double x = owner.x() + random.next();
        double y = owner.y() + random.next();
        double size = random.between(0.92, 1.08);
        double angle = Math.toRadians(random.between(-50, 50));
        var bounds = PatchCatalog.sample(sample).bounds(x, y, size, angle);
        return new VectorFigure(FigureLayer.GROUND, owner, kind.ordinal() * 4 + i, sample,
                x, y, kind.ordinal(), size, angle, bounds);
    }

    /**
     * Рисует в мировых клетках. Неровные пятна одного оттенка объединяются до полупрозрачной
     * заливки, как в исходном SVG; это исключает двойную непрозрачность на их пересечении.
     * @param pen перо рабочего блока
     * @param geometry общая карта
     * @param area рабочая область с запасом
     * @param figures выборка полных фигур в глобальном порядке
     */
    public static void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
        var mask = PlainMask.path(geometry, area);
        if (mask.getCurrentPoint() == null) {
            return;
        }
        var local = (Graphics2D) pen.create();
        try {
            // Подложка под плитками исключает щель при дробном физическом масштабе.
            local.setColor(BASE);
            local.fill(new Rectangle2D.Double(0, 0, geometry.size(), geometry.size()));
            local.clip(mask);
            patches(local, figures, new MeadowScratch(local.getTransform(), area));
        } finally {
            local.dispose();
        }
    }

    private static void patches(Graphics2D pen, List<VectorFigure> figures, MeadowScratch scratch) {
        var mid = new Path2D[PatchCatalog.COLORS];
        for (int color = 0; color < mid.length; color++) {
            mid[color] = new Path2D.Double();
        }
        for (var figure : figures) {
            checkpoint();
            if (figure.layer() == FigureLayer.GROUND) {
                var sample = PatchCatalog.sample(figure.sample());
                if (sample.kind() == PatchKind.IRREGULAR) {
                    mid[sample.color()].append(sample.transform(figure).createTransformedShape(sample.shape()), false);
                } else {
                    radial(pen, sample, figure, scratch);
                }
            }
        }
        for (int color = 0; color < mid.length; color++) {
            pen.setColor(PatchKind.IRREGULAR.color(color));
            pen.fill(mid[color]);
        }
    }

    private static void radial(Graphics2D pen, PatchSample sample, VectorFigure figure, MeadowScratch scratch) {
        pen.setPaint(sample.gradient(figure, scratch));
        pen.fill(sample.transform(figure).createTransformedShape(sample.shape()));
    }

    private static void checkpoint() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Подготовка луга отменена");
        }
    }

    /**
     * Резерв общего массива запросов краски рабочего блока.
     * @param padded физическая область с запасом
     * @return максимум байтов единственного массива
     */
    public static long scratchBytes(DeviceBounds padded) {
        return Math.multiplyExact(4L, (long) padded.width() * padded.height());
    }

    /** {@return число общих образцов вне зависимости от размера карты} */
    public static int sampleCount() {
        return PatchCatalog.size();
    }
}
