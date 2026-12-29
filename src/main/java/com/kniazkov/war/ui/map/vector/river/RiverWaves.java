package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.WaterWavePlan;
import com.kniazkov.war.ui.map.vector.water.WaterWaves;
import com.kniazkov.war.ui.map.vector.water.WaveBand;
import com.kniazkov.war.ui.map.vector.water.WaveRandom;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.util.Objects;
import java.util.function.Consumer;

/** Единая фаза морской и ориентированной речной ряби, без продольных следов. */
public final class RiverWaves {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private final RiverLandscapeField landscape;
    private final LandscapeGeometry geography;

    /**
     * Использует общее принятое поле. При интеграции заменяет WaterWaves,
     * а не рисуется после него вторым морским слоем.
     * @param landscape подготовленная география и перспектива
     */
    public RiverWaves(RiverLandscapeField landscape) {
        this.landscape = Objects.requireNonNull(landscape);
        geography = landscape.perspective().geometry().topology().geography();
    }

    /**
     * Планирует ограниченную область с запасом целых фигур.
     * @param area область в клеточных координатах
     * @return рабочий план
     */
    public RiverWavePlan plan(WorldBounds area) {
        return new RiverWavePlan(new WaterWavePlan(ShorePlan.forArea(area)));
    }

    /**
     * Верхняя граница рабочего резерва.
     * @param plan региональный план
     * @return рабочие байты без внешних растров и общего индекса
     */
    public long scratchBytes(RiverWavePlan plan) {
        return plan.scratchBytes();
    }

    /**
     * Шесть составных заливок в каноническом порядке прежнего моря.
     * Фигуры одной краски заливаются один раз, состояние пера не меняется.
     * @param pen перо мировой разметки
     * @param plan рабочая область
     */
    public void draw(Graphics2D pen, RiverWavePlan plan) {
        RiverCancellation.check();
        var field = new RiverWaveField(landscape.region(plan.field()), geography);
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / CELL, 1.0 / CELL);
            var owners = plan.waves().owners(geography.size(), geography.size());
            for (var band : WaveBand.values()) {
                drawBand(local, plan, field, band, owners.count());
            }
            RiverCancellation.check();
        } finally {
            local.dispose();
        }
    }

    private void drawBand(Graphics2D pen, RiverWavePlan plan, RiverWaveField field, WaveBand band, int owners) {
        // M/Q/L/Z: четыре типа и восемь float. Больше одного такого пути
        // одновременно не сохраняем; повторяем генератор владельцев.
        var path = new Path2D.Float(Path2D.WIND_NON_ZERO, 4 * owners * band.maximum());
        visit(plan, field, band, mark -> mark.append(path));
        pen.setColor(band.color());
        pen.setComposite(AlphaComposite.SrcOver.derive(band.opacity()));
        pen.fill(path);
    }

    void visit(RiverWavePlan plan, RiverWaveField field, WaveBand band, Consumer<RiverWaveMark> receiver) {
        var owners = plan.waves().owners(geography.size(), geography.size());
        var generator = new RiverWaveGenerator(landscape::waveNoise, field::sample, mark -> {
            if (mark.band() == band) {
                var bounds = mark.bounds();
                if (bounds.intersects(plan.visible()) && field.wet(bounds, mark.inland())) {
                    receiver.accept(mark);
                }
            }
        }, false);
        boolean cluster = band == WaveBand.CLUSTER_HEAD || band == WaveBand.CLUSTER_TAIL;
        for (int y = owners.top(); y < owners.bottom(); y++) {
            RiverCancellation.check();
            for (int x = owners.left(); x < owners.right(); x++) {
                trials(plan, generator, x, y, cluster);
            }
        }
    }

    private void trials(RiverWavePlan plan, RiverWaveGenerator generator, int column, int row, boolean cluster) {
        int count = cluster ? WaterWaves.clusterTrials(column, row) : WaterWaves.crestTrials(column, row);
        for (int trial = 0; trial < count; trial++) {
            var random = WaveRandom.forTrial(geography.fingerprint(), column, row, trial + (cluster ? 100 : 0));
            double x = CELL * (column + random.next());
            double y = CELL * (row + random.next());
            if (plan.waves().near(x, y, cluster)) {
                if (cluster) {
                    generator.cluster(x, y, random);
                } else {
                    generator.crest(x, y, random);
                }
            }
        }
    }
}
