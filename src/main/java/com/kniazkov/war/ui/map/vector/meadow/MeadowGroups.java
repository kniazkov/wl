package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

/** Детерминированные группы луга, общие локальные образцы и грубый контур исключений карты. */
public final class MeadowGroups {
    private MeadowGroups() {
    }

    /**
     * Однократно размещает группы для пространственного индекса неизменяемой сцены.
     * @param geometry география карты, без состояния партии
     * @return полные экземпляры фоновых пятен и членов групп
     */
    public static List<VectorFigure> figures(LandscapeGeometry geometry) {
        var result = new ArrayList<VectorFigure>();
        var spacing = new MeadowSpacing(geometry.size(), result);
        for (int y = 0; y < geometry.size(); y++) {
            checkpoint();
            for (int x = 0; x < geometry.size(); x++) {
                var center = MeadowCenter.at(geometry, new Cell(x, y));
                if (center != null && center.selected(geometry)) {
                    append(geometry, center, result, spacing);
                }
            }
        }
        return List.copyOf(result);
    }

    private static void append(LandscapeGeometry geometry, MeadowCenter center, List<VectorFigure> result,
                               MeadowSpacing spacing) {
        var random = new MeadowRandom(geometry.variation(center.owner(), FigureLayer.MEADOW, 1, 0));
        var kind = MeadowGroupKind.pick(random);
        int count = kind.members(random);
        int id = MeadowHalo.id(kind, random.pick(MeadowDetails.VARIANTS));
        double angle = random.between(-0.9, 0.9);
        var halo = MeadowHalo.sample(id);
        var bounds = halo.detail().bounds(center.x(), center.y(), 1, angle);
        if (!MeadowPlacement.allowed(geometry, bounds)) {
            return;
        }
        // Отрицательная глубина помещает фон всех групп под всеми растениями и их тенями.
        result.add(new VectorFigure(FigureLayer.MEADOW, center.owner(), 0, id, center.x(), center.y(),
                -1, 1, angle, bounds));
        var group = new GroupMembers(geometry, center, halo, kind, angle, spacing);
        for (int i = 0; i < count; i++) {
            group.add(i, random);
        }
    }

    /**
     * Рисует группу только по полной выборке мирового индекса, уже упорядоченной по глубине.
     * @param pen перо мирового рисунка
     * @param figures выборка сцены
     */
    public static void draw(Graphics2D pen, List<VectorFigure> figures) {
        for (var figure : figures) {
            if (figure.layer() == FigureLayer.MEADOW) {
                checkpoint();
                var sample = sample(figure.sample());
                sample.draw(pen, figure.x(), figure.y(), figure.scale(), figure.rotation());
            }
        }
    }

    static MeadowDetail sample(int id) {
        return id < MeadowDetails.sampleCount() ? MeadowDetails.sample(id) : MeadowHalo.sample(id).detail();
    }

    /** {@return число общих образцов деталей и групповых пятен} */
    public static int sampleCount() {
        return MeadowDetails.sampleCount() + MeadowHalo.count();
    }

    private static void checkpoint() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Размещение луга отменено");
        }
    }

    /** Члены одной группы в каноническом порядке; используют общий временный индекс всех групп. */
    private record GroupMembers(LandscapeGeometry geometry, MeadowCenter center, MeadowHalo halo,
                                MeadowGroupKind kind, double angle, MeadowSpacing spacing) {
        void add(int index, MeadowRandom random) {
            double u = index == 0 ? 0 : random.between(-halo.width(), halo.width());
            double v = index == 0 ? 0 : random.between(-halo.height(), halo.height());
            double x = center.x() + (u * Math.cos(angle) - v * Math.sin(angle)) / RasterScale.CELL_PIXELS;
            double y = center.y() + (u * Math.sin(angle) + v * Math.cos(angle)) / RasterScale.CELL_PIXELS;
            var family = kind.family(index, random);
            int id = MeadowDetails.id(family, random.pick(MeadowDetails.VARIANTS));
            double scale = kind.scale(family, index, random);
            double rotation = MeadowGroupKind.rotation(family, random);
            var bounds = sample(id).bounds(x, y, scale, rotation);
            if (MeadowPlacement.allowed(geometry, bounds) && spacing.clear(x, y)) {
                spacing.add(new VectorFigure(FigureLayer.MEADOW, center.owner(), index + 1, id,
                        x, y, y, scale, rotation, bounds));
            }
        }
    }
}
