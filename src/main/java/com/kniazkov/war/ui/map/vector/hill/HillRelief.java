package com.kniazkov.war.ui.map.vector.hill;

import com.kniazkov.war.ui.map.vector.RasterScale;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

/** Современный relief из hills.html, только утверждённая версия 70%. */
final class HillRelief {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private static final int GHOST = 2;
    private static final double SCALE = 0.70;

    private HillRelief() {
    }

    static List<HillBump> build(HillMask mask) {
        var result = new ArrayList<HillBump>();
        // В точности два фиктивных владельца вне каждого края, с чтением крайнего рельефа.
        for (int y = -GHOST; y < mask.height() + GHOST; y++) {
            checkpoint();
            for (int x = -GHOST; x < mask.width() + GHOST; x++) {
                if (mask.hill(x, y)) {
                    append(mask, x, y, result);
                }
            }
        }
        return List.copyOf(result);
    }

    private static void append(HillMask mask, int i, int j, List<HillBump> result) {
        double deep = depth(mask, i, j);
        var random = new HillRandom(i, j);
        double size = 0.86 + 0.28 * random.at(4);
        double z = (15 + 9 * deep) * size;
        double x = CELL * i + 18 + (random.at(0) - 0.5) * (11 + deep * 10);
        double y = CELL * j + 18 + (random.at(1) - 0.5) * (11 + deep * 7)
                + z * 0.54 + ((i & 1) == 1 ? 1 : -1) * (3.9 + deep * 2.9);
        if (!mask.hill(i, j + 1)) {
            y = Math.min(y, CELL * j + 25);
        }
        if (!mask.hill(i, j - 1)) {
            y = Math.max(y, CELL * j + 21);
        }
        double angle = (random.at(2) - 0.5) * 0.42 + 0.16 * Math.sin(y * 0.06);
        var center = new HillCenter(x, y, z, angle, deep);
        result.add(center.main(random));
        result.add(center.spur(mask, i, j, random));
    }

    private static double depth(HillMask mask, int x, int y) {
        double distance = 4;
        for (int b = -3; b <= 3; b++) {
            for (int a = -3; a <= 3; a++) {
                if (!mask.hill(x + a, y + b)) {
                    distance = Math.min(distance, Math.hypot(a, b));
                }
            }
        }
        return Math.min(1, (distance - 1) / 1.9);
    }

    static void checkpoint() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Подготовка поля холмов отменена");
        }
    }

    /** Все параметры в 100% координатах до единственного общего преобразования. */
    private record HillCenter(double x, double y, double z, double angle, double deep) {
        HillBump main(HillRandom random) {
            return scaled(x, y, 10.4 + random.at(5) * 3.0 + deep * 2.7,
                    5.7 + random.at(6) * 1.5 + deep * 1.9, angle, z);
        }

        HillBump spur(HillMask mask, int i, int j, HillRandom random) {
            int side = random.at(7) < 0.5 ? -1 : 1;
            double dx = side * (mask.hill(i + side, j) ? 12 + random.at(8) * 6 : 7 + random.at(8) * 4);
            double dy = -7 + random.at(9) * 16;
            return scaled(x + dx, y + dy, 6 + random.at(10) * 4, 5 + random.at(11) * 2,
                    angle * 0.4, z * (0.32 + random.at(12) * 0.36));
        }

        private HillBump scaled(double cx, double cy, double w, double h, double a, double amp) {
            // 0.70 применяется один раз: смещения только от точки основного бугра, а не от начала мира.
            return HillBump.of(x + (cx - x) * SCALE, y + (cy - y) * SCALE, w * SCALE, h * SCALE, a, amp * SCALE);
        }
    }

    /** Math.imul и беззнаковые сдвиги JavaScript, с намеренным переполнением int. */
    private record HillRandom(int x, int y) {
        double at(int k) {
            int value = (x + 287) * 374761393 ^ (y + 7) * 668265263 ^ (317 + k) * 1274126177;
            value = (value ^ value >>> 13) * 1274126177;
            return Integer.toUnsignedLong(value ^ value >>> 16) / 4294967296.0;
        }
    }
}
