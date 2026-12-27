package com.kniazkov.war.ui.map.vector.mountain;

/**
 * План осыпи: только центры, способные дать фрагмент в рабочую область.
 * @param area область изображения в глобальной логической сетке
 */
public record MountainScreePlan(MountainProjectionPlan area) {
    /** Проверяет полную область центров и источников до расчёта поля. */
    public MountainScreePlan {
        centers(area);
    }

    /**
     * Максимальные выступы округлённых фигур плюс AA4:
     * вправо 7, влево 6, вниз 5, вверх 6 логических пикселей.
     * @return план контакта для всех потенциальных мировых центров
     */
    public MountainContactPlan contacts() {
        return centers(area);
    }

    private static MountainContactPlan centers(MountainProjectionPlan plan) {
        return new MountainContactPlan(new MountainProjectionPlan(Math.subtractExact(plan.left(), 7),
                Math.subtractExact(plan.top(), 5), Math.addExact(plan.right(), 6),
                Math.addExact(plan.bottom(), 6), plan.margin()));
    }

    /**
     * Фаза контакта включает обе необходимые сетки. Перебор осыпи не удерживает список
     * фрагментов и использует лишь один путь из четырёх вершин и CLOSE, без пиксельного буфера.
     * @return полезная нагрузка одновременно живых маски, поля контакта и пути
     */
    public long scratchBytes() {
        return Math.addExact(contacts().scratchBytes(), MountainScreePainter.PATH_BYTES);
    }
}
