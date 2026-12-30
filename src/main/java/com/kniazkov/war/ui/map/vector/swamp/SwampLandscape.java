package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import com.kniazkov.war.ui.map.vector.contour.ContourStripPlan;
import com.kniazkov.war.ui.map.vector.contour.StripContours;
import com.kniazkov.war.ui.map.vector.river.RiverLandscape;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.Shoreline;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.Objects;
import java.util.function.DoubleBinaryOperator;

/** Влажная луговая основа и декоративные лужи, без растительности и Swing. */
public final class SwampLandscape {
    private final LandscapeGeometry geography;
    private final RiverLandscape water;
    private final SwampNoise noise;

    /**
     * Использует общую географию и принятую поверхность моря и рек;
     * не создаёт второго индекса воды и не изменяет исходные клетки.
     * @param geography общая неизменяемая география
     * @param water та же общая водная поверхность
     */
    public SwampLandscape(LandscapeGeometry geography, RiverLandscape water) {
        this.geography = Objects.requireNonNull(geography);
        this.water = Objects.requireNonNull(water);
        long fingerprint = geography.fingerprint();
        noise = new SwampNoise(new SwampRandom((int) (fingerprint ^ (fingerprint >>> 32)) ^ 2893));
    }

    /**
     * Проверяет присутствие болота в консервативном локальном охвате.
     * @param area мировая область в клетках
     * @return есть ли потенциальное влияние
     */
    public boolean nearSwamp(WorldBounds area) {
        return !area.empty() && SwampNeighborhood.near(geography, ShorePlan.forArea(area));
    }

    /**
     * Получает численный регион в общей мировой сетке.
     * @param plan область логических отсчётов
     * @return неизменяемые три поля
     */
    public SwampField region(ShorePlan plan) {
        var area = new WorldBounds(plan.left() / 36.0, plan.top() / 36.0,
                plan.right() / 36.0, plan.bottom() / 36.0);
        // Далеко от воды оба shore-множителя уже насыщены; полное поле не нужно.
        DoubleBinaryOperator distance = water.nearWater(area) ? water.signedDistance(plan) : (x, y) -> -40;
        var patches = SwampNeighborhood.patches(geography, plan);
        int limit = geography.size() * RasterScale.CELL_PIXELS;
        return SwampField.calculate(plan, new SwampSampler(noise, distance, true), patches,
                new Rectangle(0, 0, limit, limit));
    }

    /**
     * Рисует пятнадцать последовательных полупрозрачных слоёв поверх
     * существующего зелёного грунта, не изменяя перо вызывающего кода.
     * @param pen мировое перо клеточной сетки
     * @param area рабочая область
     */
    public void draw(Graphics2D pen, WorldBounds area) {
        SwampNeighborhood.checkpoint();
        if (nearSwamp(area)) {
            draw(pen, region(ShorePlan.forArea(area)));
        }
    }

    static void draw(Graphics2D pen, SwampField field) {
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / RasterScale.CELL_PIXELS, 1.0 / RasterScale.CELL_PIXELS);
            var region = contour(field.plan());
            for (var band : SwampBand.bands()) {
                SwampNeighborhood.checkpoint();
                local.setColor(band.color());
                local.setComposite(AlphaComposite.SrcOver.derive(band.opacity()));
                StripContours.draw(local, band.grid(region, field));
            }
        } finally {
            local.dispose();
        }
    }

    /**
     * Верхний резерв трёх полей и одной живой полосы контура.
     * @param area та же мировая рабочая область
     * @return рабочие байты без двух внешних растров и общих индексов
     */
    public long scratchBytes(WorldBounds area) {
        if (!nearSwamp(area)) {
            return 0;
        }
        var plan = ShorePlan.forArea(area);
        long computation = SwampNeighborhood.bytes(plan)
                + (water.nearWater(area) ? Shoreline.scratchBytes(plan) : 0);
        long painting = new ContourStripPlan(contour(plan)).scratchBytes();
        return SwampField.bytes(plan) + Math.max(computation, painting);
    }

    /** {@return полезная нагрузка новой общей таблицы, без уже существующего индекса воды} */
    public long bytes() {
        return SwampNoise.BYTES;
    }

    private static ContourRegion contour(ShorePlan plan) {
        return new ContourRegion(plan.left(), plan.top(), plan.width(), plan.height());
    }
}
