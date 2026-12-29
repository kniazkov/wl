package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.contour.ContourSample;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.util.Objects;
import java.util.function.Consumer;

/** Один Float32 буфер на все девять последовательных материалов. */
public final class RiverMaterialWorkspace {
    private final RiverMaterials materials;
    private final ShorePlan plan;
    private final float[] values;
    private volatile Thread owner;
    private long version;

    RiverMaterialWorkspace(RiverMaterials materials) {
        this.materials = materials;
        plan = materials.field().plan();
        values = new float[Math.multiplyExact(plan.width(), plan.height())];
    }

    /**
     * Синхронный потребитель читает один материал; ссылку сохранять нельзя.
     * После отмены и исключения рабочий буфер снова пригоден.
     * @param material выбранный материал
     * @param consumer временный читатель
     */
    public void withMaterial(RiverMaterial material, Consumer<ContourSample> consumer) {
        Objects.requireNonNull(material);
        Objects.requireNonNull(consumer);
        long token = acquire();
        try {
            fill(material);
            RiverCancellation.check();
            consumer.accept((x, y) -> read(token, x, y));
        } finally {
            release();
        }
    }

    private synchronized long acquire() {
        if (owner != null) {
            throw new IllegalStateException("Рабочий материал реки уже занят");
        }
        owner = Thread.currentThread();
        return ++version;
    }

    private synchronized void release() {
        owner = null;
    }

    private void fill(RiverMaterial material) {
        for (int y = plan.top(); y < plan.bottom(); y++) {
            RiverCancellation.check();
            for (int x = plan.left(); x < plan.right(); x++) {
                if ((x & 31) == 0) {
                    RiverCancellation.check();
                }
                values[index(x, y)] = materials.value(material, x, y);
            }
        }
    }

    private int index(int x, int y) {
        if (x < plan.left() || x >= plan.right() || y < plan.top() || y >= plan.bottom()) {
            throw new IndexOutOfBoundsException("Отсчёт вне области материала реки");
        }
        return (y - plan.top()) * plan.width() + x - plan.left();
    }

    private double read(long token, int x, int y) {
        if (owner != Thread.currentThread() || token != version) {
            throw new IllegalStateException("Отсчёт материала реки вне рабочего вызова");
        }
        return values[index(x, y)];
    }
}
