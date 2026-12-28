package com.kniazkov.war.ui.map.vector.water;

/** Исходная шумовая кромка с поправками изолированных клеток и центров из water.html. */
final class ShorePerturbation {
    private final ShoreCells cells;
    private final ShoreNoise noise;

    ShorePerturbation(ShoreCells cells, ShoreNoise noise) {
        this.cells = cells;
        this.noise = noise;
    }

    double distance(int x, int y, float base, float stone) {
        // Координаты исходного JS включают четыре пикселя guard.
        double u = x + ShoreSource.GUARD;
        double v = y + ShoreSource.GUARD;
        double grain = noise.at(u / 2.3, v / 2.1);
        double fine = noise.at(u / 5, v / 5);
        double breaks = noise.at(u / 16, v / 15);
        double tide = noise.at(u / 38 + 15, v / 32 + 10);
        double d = base + 7.4 * tide + 3.7 * breaks + (1.26 + 2.0 * stone) * fine
                + (.54 + .76 * stone) * grain + .33 * noise.at(u, v);
        return centre(x, y, isolated(x, y, d, breaks));
    }

    private double isolated(int x, int y, double distance, double breaks) {
        int col = Math.floorDiv(x, ShoreCells.CELL);
        int row = Math.floorDiv(y, ShoreCells.CELL);
        // Радиус 24 < 36: только ближайшие 3×3 центров, в исходном построчном порядке.
        double d = distance;
        for (int j = row - 1; j <= row + 1; j++) {
            for (int i = col - 1; i <= col + 1; i++) {
                if (cells.isolated(i, j)) {
                    double r = Math.hypot(x - i * ShoreCells.CELL - ShoreCells.HALF,
                            y - j * ShoreCells.CELL - ShoreCells.HALF);
                    if (r < 24) {
                        d += cells.sign(i, j) * (11 + 2.3 * breaks) * Math.clamp((24 - r) / 11, 0, 1);
                    }
                }
            }
        }
        return d;
    }

    private double centre(int x, int y, double distance) {
        int col = Math.floorDiv(x, ShoreCells.CELL);
        int row = Math.floorDiv(y, ShoreCells.CELL);
        double r = Math.hypot(Math.floorMod(x, ShoreCells.CELL) - ShoreCells.HALF,
                Math.floorMod(y, ShoreCells.CELL) - ShoreCells.HALF);
        int sign = cells.sign(col, row);
        return r < 16 ? distance + sign * Math.max(0, 9 - r - sign * distance)
                * Math.clamp((16 - r) / 6, 0, 1) : distance;
    }
}
