package com.kniazkov.war.ui.map.vector.mountain;

import java.util.Arrays;
import java.util.BitSet;

/** Единственный владелец примитивных массивов проекции; после публикации только чтение. */
final class MountainProjectionBuffer {
    private final MountainProjectionPlan plan;
    private final double[] source;
    private final double[] depth;
    private final float[] tone;
    private final BitSet boost;
    private boolean frozen;

    MountainProjectionBuffer(MountainProjectionPlan plan) {
        this.plan = plan;
        int size = Math.multiplyExact(plan.width(), plan.height());
        source = new double[size];
        depth = new double[size];
        tone = new float[size];
        boost = new BitSet(size);
        // За пределами экранной сетки плоская координата; никаких искусственных скал.
        for (int row = 0; row < plan.height(); row++) {
            MountainRandom.checkpoint();
            Arrays.fill(source, row * plan.width(), (row + 1) * plan.width(), plan.top() + row);
        }
    }

    void write(int x, int y, double original, double height, double value) {
        writable();
        if (plan.contains(x, y)) {
            int index = plan.index(x, y);
            source[index] = original;
            depth[index] = height;
            tone[index] = (float) Math.clamp(value, 0.05, 1);
        }
    }

    void boost(int x, int y) {
        writable();
        if (plan.contains(x, y)) {
            boost.set(plan.index(x, y));
        }
    }

    double source(int index) {
        return source[index];
    }

    double depth(int index) {
        return depth[index];
    }

    float tone(int index) {
        return tone[index];
    }

    boolean boosted(int index) {
        return boost.get(index);
    }

    MountainProjection publish() {
        writable();
        frozen = true;
        return new MountainProjection(plan, this);
    }

    private void writable() {
        if (frozen) {
            throw new IllegalStateException("Проекция гор уже опубликована");
        }
    }
}
