package com.kniazkov.war.ui.map.vector.mountain;

/** Неизменяемые видимые веса и тона скального склона в глобальной сетке. */
public final class MountainMask {
    private final MountainProjectionPlan plan;
    private final Buffer buffer;

    private MountainMask(MountainProjectionPlan plan, Buffer buffer) {
        this.plan = plan;
        this.buffer = buffer;
    }

    /** {@return область логических экранных отсчётов} */
    public MountainProjectionPlan plan() {
        return plan;
    }

    /**
     * Вес видимости до выделения контуров: 1 — порог передней грани.
     * @param x мировая экранная абсцисса
     * @param y мировая экранная ордината
     * @return непрерывный Float32 вес
     */
    public float base(int x, int y) {
        return buffer.base[plan.index(x, y)];
    }

    /**
     * Тон после маски и поправки уступа.
     * @param x мировая экранная абсцисса
     * @param y мировая экранная ордината
     * @return Float32 тон видимого скального слоя
     */
    public float tone(int x, int y) {
        return buffer.tone[plan.index(x, y)];
    }

    /**
     * Вычисляет полезную нагрузку маски до выделения массивов.
     * @param plan область результата
     * @return точная полезная нагрузка двух массивов Float32
     */
    public static long resultBytes(MountainProjectionPlan plan) {
        return 2L * Float.BYTES * plan.width() * plan.height();
    }

    /** Единственный изменяемый владелец массивов; после публикации запись запрещена. */
    static final class Buffer {
        private final MountainProjectionPlan plan;
        private final float[] base;
        private final float[] tone;
        private boolean frozen;

        Buffer(MountainProjectionPlan plan) {
            this.plan = plan;
            int count = Math.multiplyExact(plan.width(), plan.height());
            base = new float[count];
            tone = new float[count];
        }

        void write(int index, double weight, float shade) {
            writable();
            base[index] = (float) weight;
            tone[index] = shade;
        }

        MountainMask publish() {
            writable();
            frozen = true;
            return new MountainMask(plan, this);
        }

        private void writable() {
            if (frozen) {
                throw new IllegalStateException("Маска гор уже опубликована");
            }
        }
    }
}
