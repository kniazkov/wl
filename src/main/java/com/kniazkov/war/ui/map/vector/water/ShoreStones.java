package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.util.function.Consumer;

/** Последний слой берега: локально сортированные, но глобально упорядоченные камни. */
public final class ShoreStones {
    private static final int CELL = RasterScale.CELL_PIXELS;
    // r <= .39+1.2+3.6+1 = 6.19, width <= 1.43, max |x|=1.49.
    // С jitter .5, округлением .05 и AA 4 радиус охвата < 18 px.
    private static final int REACH = 20;
    private final Shoreline line;
    private final long seed;
    private final boolean hasWater;

    /**
     * Создаёт художника сортированного берегового слоя.
     * @param topology неизменяемая география открытой воды
     */
    public ShoreStones(WaterTopology topology) {
        this(new Shoreline(topology), topology.geography().fingerprint(), topology.hasWater());
    }

    ShoreStones(Shoreline line, long seed, boolean hasWater) {
        this.line = line;
        this.seed = seed;
        this.hasWater = hasWater;
    }

    /**
     * Строит региональный план без полноразмерного растра.
     * @param area рабочая мировая область
     * @return ограниченный план полос
     */
    public ShoreDetailPlan plan(WorldBounds area) {
        return new ShoreDetailPlan(ShorePlan.forArea(area));
    }

    /**
     * Резервирует одну последовательную фазу камней.
     * @param plan рабочий план
     * @param scale физический масштаб
     * @return максимальная полезная нагрузка фазы
     */
    public long scratchBytes(ShoreDetailPlan plan, RasterScale scale) {
        return hasWater ? plan.stoneBytes(scale) : 0;
    }

    /**
     * Рисует после остальных деталей берега. Каждый камень сохраняет свой
     * порядок граней; маска запрещает любую краску с неверной стороны.
     * @param pen мировое перо в клетках
     * @param plan рабочий план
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
        visit(field, side, stone -> {
            for (var face : stone.faces()) {
                canvas.single(face.color(), face.opacity(), face::append);
            }
        });
    }

    void visit(ShoreDetailField field, ShoreField.Side side, Consumer<StoneShape> receiver) {
        var owners = field.owners(REACH);
        var samples = MicroDetailSamples.of(field);
        var row = new StoneRow(owners.width());
        // Сохранить ВСЕ выборки второго цикла до испытания камня.
        var generator = new MicroDetailGenerator(samples, line.noise(), mark -> { }, row::add);
        for (int y = owners.top(); y < owners.bottom(); y++) {
            WaterTopology.checkpoint();
            for (int x = owners.left(); x < owners.right(); x++) {
                if (field.validOwner(x, y) && eligible(samples.distance().at(x, y), side)) {
                    generator.trial(x, y, WaveRandom.forTrial(seed, x, y, 300));
                }
            }
            row.drain(y, stone -> {
                // Отдельная последовательность граней владельца: сортировка,
                // обрезка и соседний блок не изменяют случайную форму.
                var shape = StoneShape.of(stone, WaveRandom.forTrial(seed, stone.column(), stone.row(), 301));
                if (field.riverFree(shape.footprint())) {
                    receiver.accept(shape);
                }
            });
        }
    }

    private static boolean eligible(float distance, ShoreField.Side side) {
        return side == ShoreField.Side.WATER ? distance > 0 && distance < 18 : distance < 0 && distance > -5;
    }
}
