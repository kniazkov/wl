package com.kniazkov.war.ui.map.vector.hill;

import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.RasterScale;
import java.util.Objects;
import java.util.concurrent.CancellationException;

/** Чистая проекция и освещение холмов над неизменяемым мировым полем, без UI и полноразмерного растра. */
public final class HillProjector {
    private final HillField field;
    private final int margin;

    /**
     * Создаёт переиспользуемый проектор одного поля.
     * @param field поле высот
     */
    public HillProjector(HillField field) {
        this.field = Objects.requireNonNull(field, "field");
        margin = Math.addExact((int) Math.ceil(field.maxHeight()), 2);
    }

    /**
     * Учитывает всё рабочее выделение до начала вычисления. Сетка не зависит от масштаба ОС.
     * @param area рабочая область блочного художника в клетках мира
     * @return логический план с включёнными узлами по обеим сторонам области
     */
    public HillProjectionPlan plan(WorldBounds area) {
        return HillProjectionPlan.forArea(area, margin);
    }

    /**
     * Проверяет, может ли область содержать светотень. Если в соседстве всех
     * экранных узлов нет HILLS, HillFade равен нулю независимо от высоты.
     * Это только отсечение рисования: полная проекция глубины остаётся доступна.
     * @param plan логическая рабочая сетка
     * @return возможна ненулевая светотень
     */
    public boolean mayShade(HillProjectionPlan plan) {
        int cell = RasterScale.CELL_PIXELS;
        int left = Math.floorDiv(plan.left(), cell) - 1;
        int top = Math.floorDiv(plan.top(), cell) - 1;
        int right = Math.floorDiv(plan.right() - 1, cell) + 1;
        int bottom = Math.floorDiv(plan.bottom() - 1, cell) + 1;
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                if (field.hill(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Проецирует конечную область. Разные запросы одного узла используют одинаковые отсчёты поля.
     * @param plan план этого поля
     * @return независимая неизменяемая выборка
     */
    public HillProjection project(HillProjectionPlan plan) {
        if (plan.verticalMargin() != margin) {
            throw new IllegalArgumentException("Недопустимый запас высоты");
        }
        checkpoint();
        int size = Math.multiplyExact(plan.width(), plan.height());
        var buffer = new HillProjectionBuffer(size);
        var columns = new HillColumns(field, plan);
        for (int x = plan.left(); x < plan.right(); x++) {
            checkpoint();
            // Начальный исходный узел выше last после проекции даже при max-height,
            // затем тень вычисляется с одним подготовительным экранным отсчётом снизу.
            new HillProjectionColumn(plan, buffer, x, columns).project(columns);
            fade(plan, buffer, x);
            if (x < plan.right() - 1) {
                columns.advance(x + 2);
            }
        }
        return buffer.publish(plan);
    }

    private void fade(HillProjectionPlan plan, HillProjectionBuffer buffer, int x) {
        for (int y = plan.top(); y < plan.bottom(); y++) {
            int index = plan.index(x, y);
            float shade = buffer.shade(index);
            if (shade != 0) {
                buffer.shade(index, (float) (shade * HillFade.factor(field, x, y)));
            }
        }
    }

    static void checkpoint() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Проекция холмов отменена");
        }
    }
}
