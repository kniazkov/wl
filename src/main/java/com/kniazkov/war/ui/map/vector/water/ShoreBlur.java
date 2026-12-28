package com.kniazkov.war.ui.map.vector.water;

/** Три исходных прямоугольных сглаживания, поочерёдно по обеим осям. */
final class ShoreBlur {
    private static final int[] RADII = {14, 11, 9};

    private ShoreBlur() {
    }

    static void smooth(float[] raw, ShoreWindow window) {
        var temporary = new float[raw.length];
        int width = window.width();
        int height = window.height();
        var horizontal = new Axis(width, height, 1, width);
        var vertical = new Axis(height, width, width, 1);
        for (int radius : RADII) {
            pass(raw, temporary, horizontal, radius);
            pass(temporary, raw, vertical, radius);
        }
    }

    private static void pass(float[] from, float[] to, Axis axis, int radius) {
        int length = axis.length();
        int rows = axis.rows();
        int step = axis.step();
        int stride = axis.stride();
        int count = 2 * radius + 1;
        for (int row = 0; row < rows; row++) {
            WaterTopology.checkpoint();
            int start = row * stride;
            for (int i = 0; i < length; i++) {
                // Суммируем окно в неизменном порядке. Поэтому результат
                // не зависит от начала строки локального рабочего блока.
                to[start + i * step] = (float) (sum(from, start, length, step, i - radius, i + radius) / count);
            }
        }
    }

    private static double sum(float[] from, int start, int length, int step, int first, int last) {
        double result = 0;
        for (int i = first; i < 0; i++) {
            result += from[start];
        }
        int end = Math.min(length - 1, last);
        for (int i = Math.max(0, first); i <= end; i++) {
            result += from[start + i * step];
        }
        for (int i = length; i <= last; i++) {
            result += from[start + (length - 1) * step];
        }
        return result;
    }
    private record Axis(int length, int rows, int step, int stride) {
    }
}
