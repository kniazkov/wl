package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.RasterScale;

/** Чистая маска скал, не содержащая пиксельных растров или игровых решений. */
public final class MountainMasker {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private final MountainDomain domain;
    private final MountainNoise noise;
    private final MountainMaskRules rules;

    /**
     * Подготавливает неизменяемый индекс площадок и проходов в том же мире, что и проектор.
     * @param terrain параметры гор и фактической дорожной сети этого мира
     */
    public MountainMasker(MountainTerrain terrain) {
        this(new MountainDomain(terrain.size(), terrain.size()), MountainNoise.world(),
                new MountainMaskWorld(terrain));
    }

    MountainMasker(MountainDomain domain, MountainNoise noise, MountainMaskRules rules) {
        this.domain = domain;
        this.noise = noise;
        this.rules = rules;
    }

    /**
     * Создаёт вычислитель контакта с теми же географическими ограничениями и шумом.
     * @return вычислитель, разделяющий неизменяемые мировые индексы
     */
    public MountainContacts contacts() {
        return new MountainContacts(domain, noise, rules);
    }

    /**
     * Создаёт потоковое размещение осыпи с теми же географическими исключениями.
     * @return независимый вычислитель осыпи
     */
    public MountainScree scree() {
        return new MountainScree(domain, rules);
    }

    /**
     * Учитывает одновременно живую маску и выход проектора, но не его уже освобождённый источник.
     * @param plan область маски и проекции
     * @return полезная нагрузка фазы маски без растров и следующих фаз
     */
    public static long scratchBytes(MountainProjectionPlan plan) {
        return Math.addExact(plan.resultBytes(), MountainMask.resultBytes(plan));
    }

    /**
     * Строит самостоятельную маску для проекции того же неизменяемого мира.
     * Исходные высоты проектора к этому моменту уже не удерживаются. Резерв этой
     * фазы: projection.plan().resultBytes() + MountainMask.resultBytes(plan).
     * @param projection исходная глубина и тон в глобальной сетке
     * @return неизменяемая маска, не удерживающая проекцию
     */
    public MountainMask mask(MountainProjection projection) {
        var plan = projection.plan();
        MountainRandom.checkpoint();
        var result = new MountainMask.Buffer(plan);
        int index = 0;
        for (int y = plan.top(); y < plan.bottom(); y++) {
            MountainRandom.checkpoint();
            for (int x = plan.left(); x < plan.right(); x++) {
                write(result, index++, projection, x, y);
            }
        }
        return result.publish();
    }

    private void write(MountainMask.Buffer result, int index, MountainProjection projection, int x, int y) {
        if (!domain.interior(x, y) || y >= domain.top() + domain.screenRows() - 1
                || rules.protectedPoint(x, y)) {
            result.write(index, -50, 0);
            return;
        }
        double weight = weight(x, y, projection.depth(x, y));
        // Порог применяется к double, затем Float32. Светлая грань исправляет уже
        // записанный тон предыдущей строки, в том числе если маска дала ноль.
        float tone = weight > 1 ? projection.tone(x, y) : 0;
        if (projection.boosted(x, y)) {
            tone = (float) (tone + .105);
        }
        result.write(index, weight, tone);
    }

    double weight(int x, int y, double depth) {
        var clearance = rules.clearance(x, y, depth);
        double groundY = clearance.near() ? y + Math.max(0, depth - 18) * .83 : y;
        double distance = distance(x, y, groundY);
        int i = x + MountainDomain.OFFSET;
        int j = y + MountainDomain.OFFSET;
        double edge = 20 + 2.2 * noise.value(i / 4.0, j / 5.0) + noise.value(i, j)
                + 3.8 * noise.value(i / 13.0, j / 12.0);
        return Math.min(Math.min(depth - 3 + noise.value(i, j) * 1.8, (edge - distance) * 1.8),
                clearance.distance() * 1.55);
    }

    private double distance(int x, int y, double groundY) {
        int column = Math.floorDiv(x, CELL);
        int row = Math.floorDiv(y, CELL);
        double distance = 60;
        for (int b = row - 1; b <= row + 1; b++) {
            for (int l = column - 1; l <= column + 1; l++) {
                if (rules.rock(l, b)) {
                    double dx = Math.max(0, Math.abs(x - CELL * l - CELL / 2.0) - 8);
                    double dy = Math.max(0, Math.abs(groundY - CELL * b - CELL / 2.0) - 8);
                    distance = Math.min(distance, Math.hypot(dx, dy));
                }
            }
        }
        return distance;
    }
}
