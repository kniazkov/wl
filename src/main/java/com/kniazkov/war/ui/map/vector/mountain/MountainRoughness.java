package com.kniazkov.war.ui.map.vector.mountain;

/** Точное смещение и сколы исходной поверхности, не проекция видимого склона. */
final class MountainRoughness {
    // |noise| <= 1, поэтому поправка к исходной вершине сверху ограничена этой суммой.
    static final double MAX_EXTRA = 2.6 * 0.34 + 1.45 + 0.6 + 0.72;
    private final MountainNoise noise;
    private final MountainDomain domain;

    MountainRoughness(MountainNoise noise, MountainDomain domain) {
        this.noise = noise;
        this.domain = domain;
    }

    float height(MountainBase base, int x, int y) {
        if (!domain.interior(x, y) || base.value(x, y) < 0.1) {
            return 0;
        }
        double i = x + (double) MountainDomain.OFFSET;
        double j = y + (double) MountainDomain.OFFSET;
        // Ограничение только общей сеткой мира, иначе на каждом стыке была бы другая выборка.
        double xx = Math.clamp(warpX(i, j), 0, domain.columns() - 2);
        double yy = Math.clamp(warpY(i, j), 0, domain.rows() - 2);
        double v = base.interpolate(xx, yy);
        double strata = 2.6 * (0.34 - Math.abs(noise.value(i / 4.2 + j / 12, j / 8)))
                + 1.45 * noise.value(i / 2.4, j / 3.6) + 0.6 * noise.value(i, j);
        return (float) Math.max(0, v + strata + 0.72 * noise.value(i / 2, j / 1.6));
    }

    double warpX(double i, double j) {
        return i + 3.8 * noise.value(i / 11, j / 14) + 1.8 * noise.value(i / 5, j / 6)
                + 0.7 * noise.value(i / 2, j / 2);
    }

    double warpY(double i, double j) {
        return j + 3.1 * noise.value(i / 13 + 77, j / 10) + 1.3 * noise.value(i / 4 + 11, j / 5)
                + 0.48 * noise.value(i / 1.9, j / 2 + 61);
    }
}
