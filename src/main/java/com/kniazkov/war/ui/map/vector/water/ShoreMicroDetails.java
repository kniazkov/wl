package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.util.function.Consumer;

/** Потоковый художник мелких береговых фигур, без сортированных камней. */
public final class ShoreMicroDetails {
    private static final int CELL = RasterScale.CELL_PIXELS;
    // Тростник выступает максимум на 8.48, jitter .5, AA 4;
    // ±16 также вмещает все остальные полные фигуры и градиент ±1.
    private static final int REACH = 16;
    private static final int TRIAL = 300;
    private final Shoreline line;
    private final long seed;
    private final boolean hasWater;

    /**
     * Создаёт локального художника по неизменяемой географии открытой воды.
     * @param topology мировая топология
     */
    public ShoreMicroDetails(WaterTopology topology) {
        this(new Shoreline(topology), topology.geography().fingerprint(), topology.hasWater());
    }

    ShoreMicroDetails(Shoreline line, long seed, boolean hasWater) {
        this.line = line;
        this.seed = seed;
        this.hasWater = hasWater;
    }

    /**
     * Строит общий ограниченный план береговых деталей.
     * @param area рабочая область в клеточной разметке
     * @return региональный план
     */
    public ShoreDetailPlan plan(WorldBounds area) {
        return new ShoreDetailPlan(ShorePlan.forArea(area));
    }

    /**
     * Верхняя граница одной последовательной фазы, без внешних изображений.
     * @param plan региональный план
     * @param scale физический масштаб
     * @return полезная нагрузка в байтах
     */
    public long scratchBytes(ShoreDetailPlan plan, RasterScale scale) {
        return hasWater ? plan.scratchBytes(scale) : 0;
    }

    /**
     * Рисует восемь составных красок на строгих сторонах береговой маски.
     * В частности, тонкая пена не отбрасывается только из-за касания кромки.
     * @param pen перо мировой клеточной разметки
     * @param plan рабочая область
     */
    public void draw(Graphics2D pen, ShoreDetailPlan plan) {
        WaterTopology.checkpoint();
        if (!hasWater) {
            return;
        }
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / CELL, 1.0 / CELL);
            new ShoreDetailRenderer(line).draw(local, plan, this::paint);
        } finally {
            local.dispose();
        }
    }

    private void paint(ShoreDetailField field, ShoreField.Side side, ShoreDetailRenderer.Canvas canvas) {
        for (var band : MicroDetailBand.values()) {
            if (band.side() == side) {
                canvas.compound(band.color(), band.opacity(), path -> visit(field, band, mark -> mark.append(path)));
            }
        }
    }

    void visit(ShoreDetailField field, MicroDetailBand band, Consumer<MicroDetailMark> receiver) {
        var owners = field.owners(REACH);
        var samples = MicroDetailSamples.of(field);
        var generator = new MicroDetailGenerator(samples, line.noise(), mark -> {
            if (mark.band() == band && field.riverFree(mark.footprint())) {
                receiver.accept(mark);
            }
        });
        for (int y = owners.top(); y < owners.bottom(); y++) {
            WaterTopology.checkpoint();
            for (int x = owners.left(); x < owners.right(); x++) {
                if (field.validOwner(x, y) && eligible(samples.distance().at(x, y), band.side())) {
                    generator.trial(x, y, WaveRandom.forTrial(seed, x, y, TRIAL));
                }
            }
        }
    }

    private static boolean eligible(float distance, ShoreField.Side side) {
        // Исключаем только владельцев, которые заведомо не могут дать
        // фигуру выбранной стороны; отдельное состояние RNG это позволяет.
        return side == ShoreField.Side.WATER ? distance > 0 && distance <= 26 : distance < 0 && distance >= -14;
    }
}
