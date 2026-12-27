package com.kniazkov.war.ui.map.vector.hill;

/** Единственный владелец двух выходных массивов; после публикации запись запрещена. */
final class HillProjectionBuffer {
    private final float[] shades;
    private final double[] sources;
    private boolean frozen;

    HillProjectionBuffer(int size) {
        shades = new float[size];
        sources = new double[size];
    }

    void write(int index, float shade, double source) {
        mutable();
        shades[index] = shade;
        sources[index] = source;
    }

    void shade(int index, float value) {
        mutable();
        shades[index] = value;
    }

    float shade(int index) {
        return shades[index];
    }

    double source(int index) {
        return sources[index];
    }

    HillProjection publish(HillProjectionPlan plan) {
        mutable();
        frozen = true;
        return new HillProjection(plan, this);
    }

    private void mutable() {
        if (frozen) {
            throw new IllegalStateException("Проекция уже опубликована");
        }
    }
}
