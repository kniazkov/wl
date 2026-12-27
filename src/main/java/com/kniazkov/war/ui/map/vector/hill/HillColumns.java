package com.kniazkov.war.ui.map.vector.hill;

/** Три переиспользуемые колонки высоты: слева, в центре и справа для производных. */
final class HillColumns {
    private final HillField field;
    private final int top;
    private float[] left;
    private float[] center;
    private float[] right;

    HillColumns(HillField field, HillProjectionPlan plan) {
        this.field = field;
        top = plan.sourceTop();
        left = new float[plan.sourceLength()];
        center = new float[left.length];
        right = new float[left.length];
        fill(left, plan.left() - 1);
        fill(center, plan.left());
        fill(right, plan.left() + 1);
    }

    private void fill(float[] column, int x) {
        for (int i = 0; i < column.length; i++) {
            if ((i & 63) == 0) {
                HillProjector.checkpoint();
            }
            // Float32Array из макета: округляем исходную высоту один раз до вычисления производных.
            column[i] = (float) field.elevation(x, top + i);
        }
    }

    void advance(int nextX) {
        float[] spare = left;
        left = center;
        center = right;
        right = spare;
        fill(right, nextX);
    }

    double height(int y) {
        return center[y - top];
    }

    double light(int y) {
        int index = y - top;
        // JS вычисляет разность значений Float32Array как double, а не как float.
        double dx = ((double) right[index] - left[index]) * 0.5;
        double dy = ((double) center[index + 1] - center[index - 1]) * 0.5;
        double m = dx * dx + dy * dy;
        double light = (1.10 * dx + 0.21 * dy + 0.71) / Math.sqrt(1 + m) - 0.71;
        return Math.clamp(light * 0.95 + Math.min(0.16, height(y) * 0.010), -0.8, 0.75);
    }
}
