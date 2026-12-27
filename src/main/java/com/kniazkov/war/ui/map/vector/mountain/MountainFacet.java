package com.kniazkov.war.ui.map.vector.mountain;

/** Ломаная грань одного конуса с заранее вычисленным поворотом. */
final class MountainFacet {
    private final MountainCone cone;
    private final double cosine;
    private final double sine;

    MountainFacet(MountainCone cone) {
        this.cone = cone;
        cosine = Math.cos(cone.angle());
        sine = Math.sin(cone.angle());
    }

    double height(int x, int y) {
        double dx = x - cone.x();
        double dy = y - cone.y();
        double u = dx * cosine + dy * sine;
        double v = dy * cosine - dx * sine;
        double d = (Math.hypot(u, v * 1.38) * 0.58 + (Math.abs(u) + Math.abs(v) * 1.28) * 0.42) / cone.radius();
        return d < 1 ? cone.height() * (1 - d) : 0;
    }
}
