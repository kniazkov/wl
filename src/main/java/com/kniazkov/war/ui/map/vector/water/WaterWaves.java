package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.util.function.Consumer;

/** Потоковый художник ветровых гребней и бликов, не хранит фигуры всей карты. */
public final class WaterWaves {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private final Shoreline line;
    private final long seed;
    private final boolean hasWater;

    /**
     * Связывает локальный источник формы волн с неизменяемой картой.
     * @param topology география открытой воды
     */
    public WaterWaves(WaterTopology topology) {
        this(new Shoreline(topology), topology.geography().fingerprint(), topology.hasWater());
    }

    WaterWaves(Shoreline line, long seed, boolean hasWater) {
        this.line = line;
        this.seed = seed;
        this.hasWater = hasWater;
    }

    /**
     * Строит ограниченную область поля и полную область фигур.
     * @param area рабочая область в клетках
     * @return локальный план
     */
    public WaterWavePlan plan(WorldBounds area) {
        return new WaterWavePlan(ShorePlan.forArea(area));
    }

    /**
     * Верхняя граница одной последовательной фазы, не включая внешние растры.
     * @param plan рабочий план
     * @return резерв в байтах
     */
    public long scratchBytes(WaterWavePlan plan) {
        return hasWater ? plan.scratchBytes() : 0;
    }

    /**
     * Рисует рябь после цветовых глубин. Один путь каждого цвета
     * заливается один раз, включая пересечения гребней одного оттенка.
     * @param pen перо мировой клеточной разметки
     * @param plan рабочая область
     */
    public void draw(Graphics2D pen, WaterWavePlan plan) {
        WaterTopology.checkpoint();
        if (!hasWater) {
            return;
        }
        var field = line.sample(plan.field());
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / CELL, 1.0 / CELL);
            var owners = plan.owners(line.source());
            for (var band : WaveBand.values()) {
                drawBand(local, plan, field, band, owners.count());
            }
            WaterTopology.checkpoint();
        } finally {
            local.dispose();
        }
    }

    private void drawBand(Graphics2D pen, WaterWavePlan plan, ShoreField field, WaveBand band, int owners) {
        // Ёмкость окончательная: M/Q/L/Z — четыре типа и ровно
        // восемь float координат. Путь не переживает этот вызов.
        var path = new Path2D.Float(Path2D.WIND_NON_ZERO, 4 * owners * band.maximum());
        visit(plan, field, band, mark -> mark.append(path));
        pen.setColor(band.color());
        pen.setComposite(AlphaComposite.SrcOver.derive(band.opacity()));
        pen.fill(path);
    }

    void visit(WaterWavePlan plan, ShoreField field, WaveBand band, Consumer<WaveMark> receiver) {
        WaterTopology.checkpoint();
        if (!plan.field().equals(field.plan())) {
            throw new IllegalArgumentException("Недостаточное поле берега для бликов");
        }
        var source = line.source();
        var owners = plan.owners(source);
        var generator = new WaveGenerator(line.noise(), field::distance, mark -> {
            if (mark.band() == band) {
                var bounds = mark.footprint();
                if (bounds.intersects(plan.visible()) && bounds.wet(field, source)) {
                    receiver.accept(mark);
                }
            }
        });
        boolean cluster = band == WaveBand.CLUSTER_HEAD || band == WaveBand.CLUSTER_TAIL;
        for (int y = owners.top(); y < owners.bottom(); y++) {
            WaterTopology.checkpoint();
            for (int x = owners.left(); x < owners.right(); x++) {
                trials(plan, generator, x, y, cluster);
            }
        }
        WaterTopology.checkpoint();
    }

    private void trials(WaterWavePlan plan, WaveGenerator generator, int column, int row, boolean cluster) {
        int count = cluster ? clusterTrials(column, row) : crestTrials(column, row);
        for (int trial = 0; trial < count; trial++) {
            var random = WaveRandom.forTrial(seed, column, row, trial + (cluster ? 100 : 0));
            double x = CELL * (column + random.next());
            double y = CELL * (row + random.next());
            if (plan.near(x, y, cluster)) {
                if (cluster) {
                    generator.cluster(x, y, random);
                } else {
                    generator.crest(x, y, random);
                }
            }
        }
    }

    /**
     * Число канонических ветровых испытаний владельца.
     * @param column колонка клетки
     * @param row строка клетки
     * @return количество испытаний
     */
    public static int crestTrials(int column, int row) {
        // На любом прямоугольнике 16×10 ровно 8300 испытаний.
        return 51 + (Math.floorMod(column + 3 * row, 8) < 7 ? 1 : 0);
    }

    /**
     * Число канонических групп бликов владельца.
     * @param column колонка клетки
     * @param row строка клетки
     * @return количество групп
     */
    public static int clusterTrials(int column, int row) {
        // На том же прямоугольнике ровно 450 центров групп.
        return 2 + (Math.floorMod(column + 5 * row, 16) < 13 ? 1 : 0);
    }
}
