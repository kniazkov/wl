package com.kniazkov.war.ui.map.vector.river;

import java.util.function.DoubleBinaryOperator;

/** Вход формул макета: мировой guard, принятое Float32 поле и осевые координаты. */
record RiverMaterialPoint(double x, double y, RiverFieldPoint field, double distance, double inland) {
    RiverMaterialPoint(double x, double y, RiverFieldPoint field) {
        this(x, y, field, field.distance(), field.inland());
    }

    double face() {
        return field.bankFace();
    }

    double stone() {
        return field.weights().stone();
    }

    double hill() {
        return field.weights().hill();
    }

    double wood() {
        return field.weights().wood();
    }

    double travel() {
        return field.channel().travel();
    }

    double transverse() {
        return field.channel().transverse();
    }

    double grain(DoubleBinaryOperator noise) {
        return noise.applyAsDouble(x / 2.3, y / 2.1);
    }

    double fine(DoubleBinaryOperator noise) {
        return noise.applyAsDouble(x / 5, y / 5);
    }

    double breaks(DoubleBinaryOperator noise) {
        return noise.applyAsDouble(x / 16, y / 15);
    }

    double tide(DoubleBinaryOperator noise) {
        return noise.applyAsDouble(x / 38 + 15, y / 32 + 10);
    }

    double rip(DoubleBinaryOperator noise) {
        return noise.applyAsDouble(x / 8, y / 2);
    }

    static double bound(double value) {
        return Math.clamp(value, 0, 1);
    }
}
