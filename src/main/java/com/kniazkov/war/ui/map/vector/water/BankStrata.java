package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.util.function.Consumer;

/** Потоковый художник оголённых слоёв суши, поверх цветовых берегов и волн. */
public final class BankStrata {
    private static final int CELL = RasterScale.CELL_PIXELS;
    // Выступ полигонов (максимум 7 logical px) плюс четыре AA-узла.
    // Ещё девять отсчётов вниз для z укладываются в field halo=24.
    private static final int REACH = 12;
    private static final int TRIAL = 200;
    private final Shoreline line;
    private final long seed;
    private final boolean hasWater;

    /**
     * Связывает неизменяемую географию с локальными испытаниями художника.
     * @param topology топология открытой воды
     */
    public BankStrata(WaterTopology topology) {
        this(new Shoreline(topology), topology.geography().fingerprint(), topology.hasWater());
    }

    BankStrata(Shoreline line, long seed, boolean hasWater) {
        this.line = line;
        this.seed = seed;
        this.hasWater = hasWater;
    }

    /**
     * Строит ограниченную региональную область деталей берега.
     * @param area рабочая область в клеточных единицах
     * @return план полос и рабочего поля
     */
    public ShoreDetailPlan plan(WorldBounds area) {
        return new ShoreDetailPlan(ShorePlan.forArea(area));
    }

    /**
     * Возвращает резерв последовательной фазы слоёв земли, без внешних изображений.
     * @param plan региональный запрос
     * @param scale итоговый физический масштаб
     * @return консервативная полезная нагрузка в байтах
     */
    public long scratchBytes(ShoreDetailPlan plan, RasterScale scale) {
        return hasWater ? plan.scratchBytes(scale) : 0;
    }

    /**
     * Рисует три составных цвета на сухой стороне без повторного наложения alpha
     * внутри одного цвета. Никакой новой географии художник не создаёт.
     * @param pen перо мировой клеточной разметки
     * @param plan региональный запрос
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
        if (side == ShoreField.Side.LAND) {
            for (var band : BankStratumBand.values()) {
                canvas.compound(band.color(), band.opacity(), path -> visit(field,
                        stratum -> stratum.polygon(band).append(path)));
            }
        }
    }

    void visit(ShoreDetailField field, Consumer<BankStratum> receiver) {
        var owners = field.owners(REACH);
        var generator = new BankStratumGenerator(field::bank, field.shore().base()::hill,
                field.shore()::distance, line.noise());
        // Оригинальный порядок x-first; RNG каждого мирового узла независим
        // от видимости, цвета и очередности запросов.
        for (int x = owners.left(); x < owners.right(); x++) {
            WaterTopology.checkpoint();
            for (int y = owners.top(); y < owners.bottom(); y++) {
                if (field.validOwner(x, y)) {
                    var stratum = generator.trial(x, y, WaveRandom.forTrial(seed, x, y, TRIAL));
                    if (stratum != null && field.riverFree(stratum.footprint())) {
                        receiver.accept(stratum);
                    }
                }
            }
        }
    }
}
