package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.water.ShoreMaterials;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.util.Objects;
import java.util.function.DoubleBinaryOperator;

/** Неизменяемый материаловый регион; обычная береговая кромка не дублируется. */
public final class RiverMaterials {
    private final RiverPerspective perspective;
    private final RiverField field;
    private final ShoreMaterials sea;
    private final DoubleBinaryOperator noise;

    RiverMaterials(RiverPerspective perspective, RiverField field, ShoreMaterials sea, DoubleBinaryOperator noise) {
        this.perspective = perspective;
        this.field = field;
        this.sea = sea;
        this.noise = noise;
    }

    /** {@return исходное защищённое поле региона} */
    public RiverField field() {
        return field;
    }

    /**
     * Один отсчёт материала без выделения полноразмерного массива.
     * @param material выбранный материал
     * @param x мировая колонка
     * @param y мировая строка
     * @return отсчёт с плавным переходом в принятую открытую воду
     */
    public float value(RiverMaterial material, int x, int y) {
        Objects.requireNonNull(material);
        var p = field.sample(x, y);
        double influence = influence(p, x, y);
        if (influence == 0) {
            return open(material, x, y);
        }
        if (material.waterOnly() && p.distance() <= 0) {
            return 0;
        }
        // Сухой отсчёт проверен по исходному защищённому полю выше.
        var point = RiverMouthBlend.point(perspective.geometry().topology(), p, sea.shore().distance(x, y), x, y);
        double value = material.evaluate(point, noise, () -> RiverShadow.at(perspective, noise, x, y));
        if (influence == 1) {
            return (float) value;
        }
        return (float) (open(material, x, y) * (1 - influence) + value * influence);
    }

    private float open(RiverMaterial material, int x, int y) {
        return material.sea() == null ? 0 : sea.value(material.sea(), x, y);
    }

    private double influence(RiverFieldPoint p, int x, int y) {
        int tile = RasterScale.CELL_PIXELS;
        var cell = new Cell(Math.floorDiv(x, tile), Math.floorDiv(y, tile));
        // На самой реке сохраняем полное русло даже при топологической поправке.
        return perspective.geometry().topology().river(cell) ? 1 : transition(p.channel().distance());
    }

    static double transition(double channel) {
        // Зона влияния начинается точно там, где поле #324 возвращает старое море.
        // Нулевая производная на обоих концах не вводит видимой границы материала.
        double t = RiverMaterialPoint.bound((channel + 24) / 12);
        return t * t * (3 - 2 * t);
    }

    /** {@return отдельный переиспользуемый рабочий массив для последовательных материалов} */
    public RiverMaterialWorkspace workspace() {
        return new RiverMaterialWorkspace(this);
    }

    /**
     * Максимум фазы береговых массивов и одного регионального Float32 материала.
     * @param plan ограниченная область
     * @return полезная нагрузка, внешние растры считаются отдельно
     */
    public static long scratchBytes(ShorePlan plan) {
        return Math.max(RiverLandscapeField.scratchBytes(plan), 24L * plan.width() * plan.height());
    }
}
