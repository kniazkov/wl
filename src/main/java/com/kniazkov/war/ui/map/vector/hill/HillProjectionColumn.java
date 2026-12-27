package com.kniazkov.war.ui.map.vector.hill;

/** Проход одной колонки снизу вверх: сохраняет только передний видимый склон. */
final class HillProjectionColumn {
    private final HillProjectionPlan plan;
    private final HillProjectionBuffer buffer;
    private final int x;
    private int last;
    private double previousY;
    private double previousLight;
    private double front = Double.NEGATIVE_INFINITY;

    HillProjectionColumn(HillProjectionPlan plan, HillProjectionBuffer buffer, int x, HillColumns columns) {
        this.plan = plan;
        this.buffer = buffer;
        this.x = x;
        // Первый отсчёт за нижней границей нужен только для gap следующей, уже видимой строки.
        last = plan.bottom();
        previousY = plan.start() - columns.height(plan.start());
        previousLight = columns.light(plan.start());
    }

    void project(HillColumns columns) {
        // Ровно одна дополнительная строка выше результата: её gap может осветлить строку top.
        for (int y = plan.start() - 1; y >= plan.top() - 2 && last >= plan.top() - 1; y--) {
            double py = y - columns.height(y);
            double light = columns.light(y);
            cross(y, py, light);
            previousY = py;
            previousLight = light;
        }
        if (last >= plan.top() - 1) {
            throw new IllegalStateException("Не завершена проекция колонки холмов");
        }
    }

    private void cross(int y, double py, double light) {
        if (py <= last) {
            // До первого пересечения любой незаполненный last ниже предыдущего проецированного узла.
            while (last >= py && last >= plan.top() - 1) {
                double t = (last - py) / (previousY - py);
                double q = light + t * (previousLight - light);
                double source = y + t;
                write(q, source, front - source);
                front = source;
                last--;
            }
        }
    }

    private void write(double light, double source, double gap) {
        if (last >= plan.top() && last < plan.bottom()) {
            int index = plan.index(x, last);
            float shade = (float) (gap > 2 ? Math.max(-0.8, light - Math.min(0.20, gap * 0.019)) : light);
            buffer.write(index, shade, source);
        }
        if (gap > 2 && last + 1 >= plan.top() && last + 1 < plan.bottom()) {
            int index = plan.index(x, last + 1);
            buffer.shade(index, (float) Math.min(0.78, buffer.shade(index) + Math.min(0.22, gap * 0.014)));
        }
    }
}
