package com.kniazkov.war.ui.map.vector.mountain;

import java.util.List;
import java.util.Objects;

/** Чистое ограниченное поле граней и сколов гор из неизменяемого мирового индекса. */
public final class MountainField {
    /** Верх высоты после двух округлений Float32 и положительной поправки фактуры. */
    public static final float MAX_HEIGHT = upper(MountainCone.MAX_HEIGHT);
    private final MountainDomain domain;
    private final List<MountainCone> cones;
    private final MountainIndex index;
    private final MountainNoise noise;
    private final float maxHeight;

    /**
     * Повторно использует мировые параметры скал и их индекс; ничего не растеризует при подготовке.
     * @param terrain неизменяемое мировое описание гор
     */
    public MountainField(MountainTerrain terrain) {
        this(new MountainDomain(terrain.size(), terrain.size()), terrain.cones(), terrain.index(),
                MountainNoise.world());
    }

    MountainField(MountainDomain domain, List<MountainCone> cones, MountainIndex index, MountainNoise noise) {
        this.domain = domain;
        this.cones = List.copyOf(cones);
        this.index = index;
        this.noise = Objects.requireNonNull(noise, "noise");
        maxHeight = cones.isEmpty() ? 0 : upper(cones.stream().mapToDouble(MountainCone::height).max().orElseThrow());
    }

    private static float upper(double height) {
        // Билинейная интерполяция не превосходит максимума Float32 источника.
        // Запас следующего float также покрывает округление double при сумме шума и интерполяции.
        return Math.nextUp((float) (Math.nextUp((float) height) + MountainRoughness.MAX_EXTRA));
    }

    MountainDomain domain() {
        return domain;
    }

    boolean mayRise(MountainFieldPlan plan) {
        return index.any(plan);
    }

    /** {@return консервативная максимальная высота именно этого поля} */
    public float maxHeight() {
        return maxHeight;
    }

    /** {@return общая неизменяемая таблица шума для следующих этапов изображения} */
    public MountainNoise noise() {
        return noise;
    }

    /**
     * Полезная нагрузка выходного/исходного Float32 массивов и индекса выбранных конусов.
     * @param plan рабочая область запроса
     * @return консервативный резерв до любых выделений, без заголовков JVM
     */
    public long scratchBytes(MountainFieldPlan plan) {
        return Math.addExact(Math.addExact(plan.resultBytes(), plan.baseBytes()), 8L * ((cones.size() + 63L) / 64));
    }

    /**
     * Вычисляет только запрошенный логический прямоугольник с конечным рабочим запасом.
     * @param plan входная глобальная сетка
     * @return самостоятельный неизменяемый результат без ссылок на временный максимум конусов
     */
    public MountainSurface sample(MountainFieldPlan plan) {
        MountainRandom.checkpoint();
        var result = new MountainSurface.Buffer(plan);
        if (!cones.isEmpty()) {
            var base = new MountainBase(plan, domain, index, cones);
            var roughness = new MountainRoughness(noise, domain);
            for (int y = plan.top(); y < plan.bottom(); y++) {
                MountainRandom.checkpoint();
                for (int x = plan.left(); x < plan.right(); x++) {
                    result.write(x, y, roughness.height(base, x, y));
                }
            }
        }
        return result.publish();
    }
}
