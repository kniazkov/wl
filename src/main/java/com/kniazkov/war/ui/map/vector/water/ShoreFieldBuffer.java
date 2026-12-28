package com.kniazkov.war.ui.map.vector.water;

/** Исключительное владение одним выходным массивом до публикации. */
final class ShoreFieldBuffer {
    private final float[] values;
    private boolean frozen;

    ShoreFieldBuffer(ShorePlan plan) {
        values = new float[Math.multiplyExact(plan.width(), plan.height())];
    }

    void distance(int index, float value) {
        writable();
        values[index] = value;
    }

    float distance(int index) {
        return values[index];
    }

    ShoreField publish(ShoreBaseField base) {
        writable();
        frozen = true;
        return new ShoreField(base, this);
    }

    private void writable() {
        if (frozen) {
            throw new IllegalStateException("Поле кромки уже опубликовано");
        }
    }
}
