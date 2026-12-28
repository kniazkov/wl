package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.contour.ContourSample;
import java.util.Objects;
import java.util.function.Consumer;

/** Один переиспользуемый Float32 массив; отсчёты доступны лишь в пределах вызова. */
public final class ShoreMaterialWorkspace {
    private final ShoreMaterials materials;
    private final ShorePlan plan;
    private final float[] values;
    private volatile Thread owner;
    private long version;

    ShoreMaterialWorkspace(ShoreMaterials materials) {
        this.materials = materials;
        plan = materials.shore().plan();
        values = new float[Math.multiplyExact(plan.width(), plan.height())];
    }

    /**
     * Заполняет единственный массив одним материалом и передаёт временное чтение.
     * Повторный вызов из обработчика запрещён; и после исключения буфер пригоден повторно.
     * @param material выбранный материал
     * @param consumer синхронный потребитель неизменяемых отсчётов текущего материала
     */
    public void withMaterial(ShoreMaterial material, Consumer<ContourSample> consumer) {
        Objects.requireNonNull(material);
        Objects.requireNonNull(consumer);
        long token = acquire();
        try {
            fill(material);
            WaterTopology.checkpoint();
            consumer.accept((x, y) -> read(token, x, y));
        } finally {
            release();
        }
    }

    private synchronized long acquire() {
        if (owner != null) {
            throw new IllegalStateException("Рабочий материал уже занят");
        }
        owner = Thread.currentThread();
        return ++version;
    }

    private synchronized void release() {
        owner = null;
    }

    private void fill(ShoreMaterial material) {
        for (int y = plan.top(); y < plan.bottom(); y++) {
            WaterTopology.checkpoint();
            for (int x = plan.left(); x < plan.right(); x++) {
                values[plan.index(x, y)] = materials.value(material, x, y);
            }
        }
    }

    private double read(long token, int x, int y) {
        if (owner != Thread.currentThread() || token != version) {
            throw new IllegalStateException("Отсчёт материала вне рабочего вызова");
        }
        return values[plan.index(x, y)];
    }
}
