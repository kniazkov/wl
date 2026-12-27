package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.util.Objects;

/** Чистая ограниченная проекция гор, предшествующая маске скал и их визуальным слоям. */
public final class MountainProjector {
    private final MountainField field;
    private final int margin;

    /**
     * Создаёт переиспользуемый проектор мирового поля гор.
     * @param field исходное неизменяемое поле
     */
    public MountainProjector(MountainField field) {
        this.field = Objects.requireNonNull(field, "field");
        margin = (int) Math.ceil(field.maxHeight()) + 1;
    }

    /**
     * Строит оговорённую глобальную сетку независимо от физического масштаба.
     * @param area мировая область блока
     * @return план проекции и ограниченной выборки поля
     */
    public MountainProjectionPlan plan(WorldBounds area) {
        return MountainProjectionPlan.forArea(area, margin);
    }

    boolean mayProject(MountainProjectionPlan plan) {
        return field.mayRise(plan.sourcePlan());
    }

    /**
     * Консервативный общий резерв: учитывает даже сумму всех буферов фаз,
     * хотя временный максимум конусов исчезает до выделения массивов проекции.
     * @param plan план запроса
     * @return количество байтов учитываемых примитивов
     */
    public long scratchBytes(MountainProjectionPlan plan) {
        return Math.addExact(field.scratchBytes(plan.sourcePlan()), plan.resultBytes());
    }

    /**
     * Выполняет ограниченную выборку поля, затем точную проекцию передних склонов.
     * @param plan план, рассчитанный для этого поля
     * @return самостоятельная неизменяемая проекция
     */
    public MountainProjection project(MountainProjectionPlan plan) {
        if (plan.margin() != margin) {
            throw new IllegalArgumentException("Недопустимый запас проекции гор");
        }
        MountainRandom.checkpoint();
        var heights = field.sample(plan.sourcePlan());
        var output = new MountainProjectionBuffer(plan);
        var domain = field.domain();
        int left = Math.max(plan.left(), domain.left() + 1);
        int right = Math.min(plan.right(), domain.right() - 1);
        for (int x = left; x < right; x++) {
            MountainRandom.checkpoint();
            new MountainProjectionColumn(x, heights, field.noise(), domain, output).project(plan);
        }
        return output.publish();
    }
}
