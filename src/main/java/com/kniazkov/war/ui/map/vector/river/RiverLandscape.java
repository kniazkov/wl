package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.GroundRoots;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.water.ShoreField;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.WaterLandscape;
import com.kniazkov.war.ui.map.vector.water.WaterTopology;
import java.awt.Graphics2D;
import java.util.function.DoubleBinaryOperator;

/** Общая региональная поверхность моря и рек; независима от Swing и рельефного foreground. */
public final class RiverLandscape {
    private final RiverTopology topology;
    private final WaterTopology sea;
    private final WaterLandscape water;
    private final RiverLandscapeField field;
    private final RiverRenderer renderer;
    private final RiverDecor decor;

    /**
     * Готовит единственный неизменяемый индекс русла и общей береговой кромки.
     * @param geography неизменяемая карта, в том числе мосты над настоящими реками
     */
    public RiverLandscape(LandscapeGeometry geography) {
        topology = new RiverTopology(geography);
        sea = new WaterTopology(geography);
        water = new WaterLandscape(sea);
        field = topology.hasRiver() ? new RiverLandscapeField(new RiverGeometry(topology), water.shoreline()) : null;
        renderer = field == null ? null : new RiverRenderer(field);
        decor = field == null ? null : new RiverDecor(field);
    }

    /**
     * Быстро исключает области без возможного влияния водной поверхности.
     * @param area рабочий регион
     * @return есть ли воздействие моря либо реки
     */
    public boolean nearWater(WorldBounds area) {
        return nearRiver(area) || water.nearWater(area);
    }

    /**
     * Отдельная последовательная фаза сухих опор перед художниками рельефа.
     * @param area регион опор
     * @return временный предикат мировых координат
     */
    public GroundRoots roots(WorldBounds area) {
        return field == null ? water.roots(area) : new RiverRoots(field, area, sea.hasWater());
    }

    /**
     * Наносит общий материал и декор на готовый грунт. На далёком от
     * русла море сохраняется существующий художник без второй заливки.
     * @param pen мировое перо клеточной сетки
     * @param area рабочий регион
     */
    public void draw(Graphics2D pen, WorldBounds area) {
        RiverCancellation.check();
        if (!nearRiver(area)) {
            water.draw(pen, area);
            return;
        }
        if (!sea.hasWater()) {
            RiverNeighborhood.support(topology, area).ifPresent(support -> {
                renderer.draw(pen, renderer.plan(support));
                decor.draw(pen, decor.plan(support));
            });
            return;
        }
        renderer.draw(pen, renderer.plan(area));
        decor.draw(pen, decor.plan(area), () -> water.drawMixedBanks(pen, area, this::distance),
                () -> water.drawMixedStones(pen, area, this::distance));
    }

    /**
     * Выдаёт готовый знаковый снимок для отдельной фазы рисунка болот.
     * Положительная сторона принадлежит принятой водной поверхности.
     * @param plan ограниченный регион мировых логических отсчётов
     * @return неизменяемое поле с округлением к ближайшему логическому пикселю
     */
    public DoubleBinaryOperator signedDistance(ShorePlan plan) {
        var shore = water.shoreline().sample(plan);
        return field == null ? shore::distance : distance(shore);
    }

    private DoubleBinaryOperator distance(ShoreField shore) {
        var combined = field.region(shore);
        // Морская маска вычисляется по тому же ShoreField, без второго
        // массива. Морские RNG и отсчёты генератора остаются прежними.
        return (x, y) -> combined.sample(Math.toIntExact(Math.round(x)),
                Math.toIntExact(Math.round(y))).distance();
    }

    /**
     * Верхний рабочий резерв одной из последовательных фаз.
     * @param padded физическая рабочая область
     * @param area тот же регион в клетках
     * @return байты временных массивов без внешних растров
     */
    public long scratchBytes(DeviceBounds padded, WorldBounds area) {
        long coast = water.scratchBytes(padded, area);
        if (!nearRiver(area)) {
            return field == null ? coast : Math.max(coast, RiverRoots.scratchBytes(area));
        }
        var scale = new RasterScale(ratio(padded.width(), area.right() - area.left()),
                ratio(padded.height(), area.bottom() - area.top()));
        long material = renderer.scratchBytes(renderer.plan(area));
        long details = decor.scratchBytes(decor.plan(area), scale);
        return Math.max(Math.max(coast, material), Math.max(details, RiverRoots.scratchBytes(area)));
    }

    /** {@return полезная нагрузка общих численных индексов, без заголовков объектов Java} */
    public long bytes() {
        long payload = field == null ? topology.bytes() + water.shoreline().indexBytes() : field.bytes();
        return sea.indexBytes() + payload;
    }

    /** {@return консервативный пик численных массивов при подготовке общих индексов} */
    public long preparationBytes() {
        long coast = topology.bytes() + sea.preparationBytes() + water.shoreline().indexBytes();
        return field == null ? coast : Math.max(coast, sea.indexBytes() + field.preparationBytes());
    }

    private boolean nearRiver(WorldBounds area) {
        return field != null && RiverNeighborhood.near(topology, area);
    }

    private static double ratio(int pixels, double cells) {
        return Math.clamp(Math.nextUp(pixels / (cells * RasterScale.CELL_PIXELS)), RasterScale.MIN_RATIO, 2.000000001);
    }
}
