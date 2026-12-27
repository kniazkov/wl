package com.kniazkov.war.ui.map.vector.mountain;

/** Неизменяемый результат одного ограниченного запроса поля высот, без исходного буфера. */
public final class MountainSurface {
    private final MountainFieldPlan plan;
    private final Buffer buffer;

    private MountainSurface(MountainFieldPlan plan, Buffer buffer) {
        this.plan = plan;
        this.buffer = buffer;
    }

    /** {@return план логических отсчётов} */
    public MountainFieldPlan plan() {
        return plan;
    }

    /**
     * Высота после деформации и сколов, в логических пикселях.
     * @param x мировая абсцисса
     * @param y мировая ордината
     * @return высота неизменяемого отсчёта Float32
     */
    public float height(int x, int y) {
        return buffer.value(plan.index(x, y));
    }

    /** Владелец результата: заполнение допускается только до единственной публикации. */
    static final class Buffer {
        private final MountainFieldPlan plan;
        private final float[] values;
        private boolean frozen;

        Buffer(MountainFieldPlan plan) {
            this.plan = plan;
            values = new float[Math.multiplyExact(plan.width(), plan.height())];
        }

        void write(int x, int y, float height) {
            if (frozen) {
                throw new IllegalStateException("Поверхность уже опубликована");
            }
            values[plan.index(x, y)] = height;
        }

        float value(int index) {
            return values[index];
        }

        MountainSurface publish() {
            if (frozen) {
                throw new IllegalStateException("Повторная публикация поверхности");
            }
            frozen = true;
            return new MountainSurface(plan, this);
        }
    }
}
