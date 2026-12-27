package com.kniazkov.war.ui.map.vector.mountain;

/** Конечное ядро рассеивания исходного макета: одна таблица на тип края. */
final class MountainContactKernel {
    private static final int LEFT = -5;
    private static final int RIGHT = 12;
    private static final int WIDTH = RIGHT - LEFT + 1;
    static final MountainContactKernel DROP = new MountainContactKernel(true);
    static final MountainContactKernel SIDE = new MountainContactKernel(false);
    private final int depth;
    private final float[] toe;
    private final float[] shadow;

    private MountainContactKernel(boolean drop) {
        depth = drop ? 10 : 5;
        toe = new float[(depth + 1) * WIDTH];
        shadow = new float[toe.length];
        for (int j = 0; j <= depth; j++) {
            for (int i = LEFT; i <= RIGHT; i++) {
                int index = j * WIDTH + i - LEFT;
                // Float32 округление каждого вклада эквивалентно округлению
                // максимума с уже сохранённым Float32: округление монотонно.
                shadow[index] = (float) Math.max(0, 1 - Math.hypot((i - 2) / 8.0, (j - 1) / 6.0));
                if (drop || i != 0) {
                    toe[index] = (float) Math.max(0, 1 - Math.hypot(i / 5.0, j / (drop ? 9.0 : 3.0)));
                }
            }
        }
    }

    void scatter(MountainContactPlan plan, MountainContactField.Buffer result, int x, int y) {
        var output = plan.output();
        int top = Math.max(0, output.top() - y);
        int bottom = Math.min(depth, output.bottom() - 1 - y);
        int left = Math.max(LEFT, output.left() - x);
        int right = Math.min(RIGHT, output.right() - 1 - x);
        for (int j = top; j <= bottom; j++) {
            int index = output.index(x + left, y + j);
            for (int i = left; i <= right; i++) {
                int k = j * WIDTH + i - LEFT;
                result.maximize(index++, toe[k], shadow[k]);
            }
        }
    }
}
