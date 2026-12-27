package com.kniazkov.war.ui.map.vector.mountain;

/**
 * Выходная область контакта и минимальная асимметричная область исходной маски.
 * @param output мировая логическая сетка результата
 */
public record MountainContactPlan(MountainProjectionPlan output) {
    /** Проверяет допустимость полного рабочего запроса до выделения массивов. */
    public MountainContactPlan {
        expanded(output);
    }

    /**
     * Источник ядра лежит на -12..+5 по X и -10..0 по Y относительно результата.
     * Для проверки уступа нужны ещё левый, правый и нижний соседи источника.
     * @return минимальный прямоугольник маски со всеми такими соседями
     */
    public MountainProjectionPlan maskPlan() {
        return expanded(output);
    }

    private static MountainProjectionPlan expanded(MountainProjectionPlan plan) {
        return new MountainProjectionPlan(Math.subtractExact(plan.left(), 13),
                Math.subtractExact(plan.top(), 10), Math.addExact(plan.right(), 6),
                Math.addExact(plan.bottom(), 1), plan.margin());
    }

    /** {@return два выходных массива Float32, без маски и исходной проекции} */
    public long resultBytes() {
        return 2L * Float.BYTES * output.width() * output.height();
    }

    /**
     * Учитывает только одновременно живые маску и поля контакта.
     * Исходное поле высот и проекция в этой фазе не требуются.
     * @return полезная нагрузка фазы контакта
     */
    public long scratchBytes() {
        return Math.addExact(MountainMask.resultBytes(maskPlan()), resultBytes());
    }
}
