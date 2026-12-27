package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.WorldBounds;

/**
 * Ограниченная мировая экранная сетка проекции скал.
 * @param left первая колонка
 * @param top первая строка
 * @param right исключённая правая граница
 * @param bottom исключённая нижняя граница
 * @param margin запас исходных строк для начала проекции выше проверяемого экранного отсчёта
 */
public record MountainProjectionPlan(int left, int top, int right, int bottom, int margin) {
    /** Обычная максимальная блочная сетка с запасом будущей осыпи и градиента. */
    public static final int MAX_SIDE = MountainFieldPlan.BLOCK_SIDE + 2 * 14;

    /** Проверяет размер, ограничение запаса и возможность расширения исходного запроса. */
    public MountainProjectionPlan {
        if (left >= right || top >= bottom || (long) right - left > MAX_SIDE || (long) bottom - top > MAX_SIDE
                || margin < 1 || margin > Math.ceil(MountainField.MAX_HEIGHT) + 1) {
            throw new IllegalArgumentException("Недопустимая область проекции гор");
        }
        Math.subtractExact(left, 1);
        Math.addExact(right, 1);
        Math.subtractExact(top, 2);
        Math.addExact(Math.addExact(bottom, margin), 2);
    }

    static MountainProjectionPlan forArea(WorldBounds area, int margin) {
        var plan = MountainFieldPlan.forArea(area);
        return new MountainProjectionPlan(plan.left(), plan.top(), plan.right(), plan.bottom(), margin);
    }

    /**
     * Исходные отсчёты поля: по обеим сторонам градиентные соседи,
     * снизу подготовительная строка и запас подъёма, сверху ещё один
     * экранный отсчёт с его градиентом для коррекции нижнего уступа.
     * @return ограниченный план исходных высот
     */
    public MountainFieldPlan sourcePlan() {
        return new MountainFieldPlan(left - 1, top - 2, right + 1, bottom + margin + 2);
    }

    /** {@return число колонок проекции} */
    public int width() {
        return right - left;
    }

    /** {@return число строк проекции} */
    public int height() {
        return bottom - top;
    }

    /** {@return два массива double, массив float и один бит на узел} */
    public long resultBytes() {
        long count = (long) width() * height();
        return (2L * Double.BYTES + Float.BYTES) * count + 8 * ((count + 63) / 64);
    }

    boolean contains(int x, int y) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    int index(int x, int y) {
        if (!contains(x, y)) {
            throw new IndexOutOfBoundsException("Отсчёт вне проекции гор");
        }
        return (y - top) * width() + x - left;
    }
}
