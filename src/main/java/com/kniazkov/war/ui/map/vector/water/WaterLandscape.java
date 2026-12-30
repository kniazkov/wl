package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.GroundRoots;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.util.function.DoubleBinaryOperator;
import java.util.function.Function;

/** Все принятые художники открытой воды на общей неизменяемой кромке сцены. */
public final class WaterLandscape {
    private final WaterTopology topology;
    private final Shoreline line;
    private final WaterRenderer materials;
    private final WaterWaves waves;
    private final BankStrata strata;
    private final ShoreMicroDetails details;
    private final ShoreStones stones;

    /**
     * Создаёт одну кромку и таблицу шума для всех последовательных фаз.
     * @param topology реальная топология открытой воды
     */
    public WaterLandscape(WaterTopology topology) {
        this.topology = topology;
        line = new Shoreline(topology);
        long seed = topology.geography().fingerprint();
        boolean wet = topology.hasWater();
        materials = new WaterRenderer(line);
        waves = new WaterWaves(line, seed, wet);
        strata = new BankStrata(line, seed, wet);
        details = new ShoreMicroDetails(line, seed, wet);
        stones = new ShoreStones(line, seed, wet);
    }

    /** {@return общая неизменяемая кромка для сопряжения с руслом} */
    public Shoreline shoreline() {
        return line;
    }

    /**
     * Быстро исключает гарантированно не затрагиваемые водой области.
     * @param area рабочая область
     * @return вода может влиять на рисунок
     */
    public boolean nearWater(WorldBounds area) {
        return topology.hasWater() && WaterNeighborhood.of(topology, area).water();
    }

    /**
     * Выдаёт временный сухой предикат для травы, групп и деревьев.
     * Хранить его только в отдельной фазе корней.
     * @param area рабочая область
     * @return региональный предикат
     */
    public GroundRoots roots(WorldBounds area) {
        var region = WaterNeighborhood.of(topology, area);
        return region.water() && region.land() ? new ShoreRoots(line, area) : GroundRoots.ALL;
    }

    /**
     * Наносит береговые полосы, глубину, блики и все три фазы мелких деталей.
     * @param pen мировое перо на готовом грунте
     * @param area рабочая область
     */
    public void draw(Graphics2D pen, WorldBounds area) {
        var region = WaterNeighborhood.of(topology, area);
        if (!region.water()) {
            return;
        }
        materials.draw(pen, materials.plan(area));
        waves.draw(pen, waves.plan(area));
        if (region.land()) {
            var local = (Graphics2D) pen.create();
            try {
                local.scale(1.0 / RasterScale.CELL_PIXELS, 1.0 / RasterScale.CELL_PIXELS);
                new ShoreDetailRenderer(line).draw(local, strata.plan(area), strata::paint, details::paint,
                        stones::paint);
            } finally {
                local.dispose();
            }
        }
    }

    /**
     * Только морские слои грунта и малые детали. Владелец и RNG остаются
     * прежними; знак проверяется также по общему полю. Речной художник
     * принимает только противоположную группу охватов.
     * @param pen мировое перо
     * @param area регион
     * @param distance источник общего знака по уже живому полю берега
     */
    public void drawMixedBanks(Graphics2D pen, WorldBounds area,
                               Function<ShoreField, DoubleBinaryOperator> distance) {
        drawMixed(pen, area, distance, strata::paint, details::paint);
    }

    /**
     * Только морские камни в последней фазе смешанного ландшафта.
     * @param pen мировое перо
     * @param area регион
     * @param distance источник общего знака по уже живому полю берега
     */
    public void drawMixedStones(Graphics2D pen, WorldBounds area,
                                Function<ShoreField, DoubleBinaryOperator> distance) {
        drawMixed(pen, area, distance, stones::paint);
    }

    private void drawMixed(Graphics2D pen, WorldBounds area, Function<ShoreField, DoubleBinaryOperator> distance,
                           ShoreDetailRenderer.Painter... painters) {
        var region = WaterNeighborhood.of(topology, area);
        if (!region.water() || !region.land()) {
            return;
        }
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / RasterScale.CELL_PIXELS, 1.0 / RasterScale.CELL_PIXELS);
            new ShoreDetailRenderer(line).mixed(local, strata.plan(area), distance, painters);
        } finally {
            local.dispose();
        }
    }

    /**
     * Максимум последовательных независимых фаз, без удержания поля корней при рисовании.
     * @param padded физическая область
     * @param area та же область в клетках
     * @return верхний резерв рабочих массивов без внешних растров
     */
    public long scratchBytes(DeviceBounds padded, WorldBounds area) {
        var region = WaterNeighborhood.of(topology, area);
        if (!region.water()) {
            return 0;
        }
        long bytes = Math.max(materials.scratchBytes(materials.plan(area)), waves.scratchBytes(waves.plan(area)));
        if (region.land()) {
            var scale = scale(padded, area);
            var plan = strata.plan(area);
            long detail = Math.max(strata.scratchBytes(plan, scale), stones.scratchBytes(plan, scale));
            bytes = Math.max(bytes, Math.max(detail, ShoreRoots.scratchBytes(area)));
        }
        return bytes;
    }

    private static RasterScale scale(DeviceBounds padded, WorldBounds area) {
        // WorldBounds вычислены делением на физический масштаб. Обратное
        // преобразование допускает лишь погрешность последнего разряда.
        return new RasterScale(ratio(padded.width(), area.right() - area.left()),
                ratio(padded.height(), area.bottom() - area.top()));
    }

    private static double ratio(int pixels, double cells) {
        return Math.clamp(Math.nextUp(pixels / (cells * RasterScale.CELL_PIXELS)), RasterScale.MIN_RATIO, 2.000000001);
    }
}
