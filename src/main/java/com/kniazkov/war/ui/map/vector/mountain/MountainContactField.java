package com.kniazkov.war.ui.map.vector.mountain;

/** Независимые неизменяемые поля контактной тени и подножия гор. */
public final class MountainContactField {
    private final MountainContactPlan plan;
    private final Buffer buffer;

    private MountainContactField(MountainContactPlan plan, Buffer buffer) {
        this.plan = plan;
        this.buffer = buffer;
    }

    /** {@return мировая логическая область результата} */
    public MountainContactPlan plan() {
        return plan;
    }

    /**
     * Сила контактной тени, максимум всех вкладов, не сумма прозрачностей.
     * @param x экранная абсцисса
     * @param y экранная ордината
     * @return Float32 сила тени
     */
    public float shadow(int x, int y) {
        return buffer.shadow[plan.output().index(x, y)];
    }

    /**
     * Сила подножия после однократной коррекции шумом.
     * @param x экранная абсцисса
     * @param y экранная ордината
     * @return Float32 сила подножия
     */
    public float toe(int x, int y) {
        return buffer.toe[plan.output().index(x, y)];
    }

    /** Владеет массивами без копий, изменяемыми лишь до публикации. */
    static final class Buffer {
        private final MountainContactPlan plan;
        private final float[] toe;
        private final float[] shadow;
        private boolean frozen;

        Buffer(MountainContactPlan plan) {
            this.plan = plan;
            int count = Math.multiplyExact(plan.output().width(), plan.output().height());
            toe = new float[count];
            shadow = new float[count];
        }

        void maximize(int index, float foot, float shade) {
            writable();
            toe[index] = Math.max(toe[index], foot);
            shadow[index] = Math.max(shadow[index], shade);
        }

        float toe(int index) {
            return toe[index];
        }

        float shadow(int index) {
            return shadow[index];
        }

        void finish(int index, float foot, float shade) {
            writable();
            toe[index] = foot;
            shadow[index] = shade;
        }

        MountainContactField publish() {
            writable();
            frozen = true;
            return new MountainContactField(plan, this);
        }

        private void writable() {
            if (frozen) {
                throw new IllegalStateException("Поля контакта уже опубликованы");
            }
        }
    }
}
