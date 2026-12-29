package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.Objects;

/** Мировая береговая кромка с независимыми ограниченными запросами. */
public final class Shoreline {
    private final ShoreSource source;
    private final ShoreBase base;
    private final ShorePerturbation perturbation;
    private final ShoreProtection protection;
    private final ShoreNoise noise;

    /**
     * Подготавливает стабильный шум и клеточный индекс по неизменяемой географии.
     * @param topology топология открытой воды
     */
    public Shoreline(WaterTopology topology) {
        this(ShoreSource.of(Objects.requireNonNull(topology)), seed(topology.geography().fingerprint()));
    }

    /**
     * Чистое численное поле из той же географии, без построения
     * контуров открытой воды для других художников.
     * @param geography исходная общая география
     */
    public Shoreline(LandscapeGeometry geography) {
        this(ShoreSource.of(Objects.requireNonNull(geography)), seed(geography.fingerprint()));
    }

    Shoreline(ShoreSource source, int seed) {
        WaterTopology.checkpoint();
        this.source = source;
        base = new ShoreBase(source);
        var cells = new ShoreCells(source);
        noise = new ShoreNoise(seed);
        perturbation = new ShorePerturbation(cells, noise);
        protection = new ShoreProtection(cells);
    }

    /**
     * Вычисляет окончательное знаковое поле; истинный край продолжен ближайшим
     * внутренним guard-отсчётом, как в исходном land.shore.
     * @param plan ограниченная мировая область
     * @return неизменяемый региональный результат
     */
    public ShoreField sample(ShorePlan plan) {
        var field = base.sampleInner(plan);
        var buffer = new ShoreFieldBuffer(plan);
        // У истинного края исходные weights и blur доступны также на guard ±4.
        // Для итогового шума используем guard ±3: оригинал не записывает наружную строку.
        for (int y = plan.top(); y < plan.bottom(); y++) {
            WaterTopology.checkpoint();
            for (int x = plan.left(); x < plan.right(); x++) {
                buffer.distance(plan.index(x, y), (float) precise(field, x, y));
            }
        }
        return buffer.publish(field);
    }

    /**
     * Подготавливает исходную кромку и чистые отсчёты семи материалов одной области.
     * Ни один массив материала не выделяется до отдельного запроса рабочего буфера.
     * @param plan ограниченная мировая область
     * @return материалы, связанные именно с этим источником географии и шума
     */
    public ShoreMaterials materials(ShorePlan plan) {
        return new ShoreMaterials(this, sample(plan));
    }

    double precise(ShoreBaseField field, int x, int y) {
        int u = innerX(x);
        int v = innerY(y);
        double original = perturbation.distance(u, v, field.distance(x, y), field.stone(x, y));
        // Исходные материалы используют double до записи dist[k] в Float32.
        return protection.distance(u, v, original);
    }

    int innerX(int x) {
        return source.x(x, ShoreSource.GUARD - 1);
    }

    int innerY(int y) {
        return source.y(y, ShoreSource.GUARD - 1);
    }

    double original(ShoreBaseField field, int x, int y) {
        return perturbation.distance(x, y, field.distance(x, y), field.stone(x, y));
    }

    /**
     * Общий неизменяемый шум береговых фаз; координаты уже включают guard.
     * @param x координата шума
     * @param y координата шума
     * @return гладкий билинейный отсчёт
     */
    public double noiseAt(double x, double y) {
        return noise.at(x, y);
    }

    ShoreSource source() {
        return source;
    }

    ShoreNoise noise() {
        return noise;
    }

    /**
     * Верхняя граница одновременной полезной нагрузки рабочих полей, без
     * двух внешних ARGB-изображений. Сначала освобождаются поля blur,
     * затем выделяется пятый массив результата.
     * @param plan ограниченная мировая область
     * @return максимальный рабочий резерв в байтах
     */
    public static long scratchBytes(ShorePlan plan) {
        long result = plan.resultBytes() + plan.resultBytes() / 4;
        return Math.max(plan.scratchBytes(), result);
    }

    /** {@return полезная нагрузка общей таблицы шума и клеточного индекса} */
    public long indexBytes() {
        return ShoreNoise.MEMORY + (long) source.columns() * source.rows();
    }

    private static int seed(long fingerprint) {
        return (int) (fingerprint ^ (fingerprint >>> 32)) ^ 84615;
    }

}
