package com.kniazkov.war.ui.map.vector.water;

/** Единственный владелец четырёх выходных массивов; фаза весов начинается после расстояния. */
final class ShoreBuffer {
    private final ShorePlan plan;
    private final float[] distance;
    private float[] hills;
    private float[] stone;
    private float[] wood;
    private boolean frozen;

    ShoreBuffer(ShorePlan plan) {
        this.plan = plan;
        distance = new float[Math.multiplyExact(plan.width(), plan.height())];
    }

    void distance(int index, float value) {
        writable();
        if (hills != null) {
            throw new IllegalStateException("Фаза расстояния уже завершена");
        }
        distance[index] = value;
    }

    void beginWeights() {
        writable();
        if (hills != null) {
            throw new IllegalStateException("Фаза весов уже начата");
        }
        hills = new float[distance.length];
        stone = new float[distance.length];
        wood = new float[distance.length];
    }

    void weights(int index, float hillValue, float stoneValue, float woodValue) {
        writable();
        readyWeights();
        hills[index] = hillValue;
        stone[index] = stoneValue;
        wood[index] = woodValue;
    }

    float distance(int index) {
        return distance[index];
    }

    float hill(int index) {
        return hills[index];
    }

    float stone(int index) {
        return stone[index];
    }

    float wood(int index) {
        return wood[index];
    }

    ShoreBaseField publish() {
        writable();
        readyWeights();
        frozen = true;
        return new ShoreBaseField(plan, this);
    }

    private void readyWeights() {
        if (hills == null) {
            throw new IllegalStateException("Фаза весов не начата");
        }
    }

    private void writable() {
        if (frozen) {
            throw new IllegalStateException("Поле берега уже опубликовано");
        }
    }
}
