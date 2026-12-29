package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.WaterWavePlan;
import java.util.Objects;

/**
 * Ограниченная общая фаза ряби и бликов с тем же запасом целых фигур, что у моря.
 * @param waves принятый план мировых владельцев и численного поля
 */
public record RiverWavePlan(WaterWavePlan waves) {
    /** Проверяет наличие ограниченного плана. */
    public RiverWavePlan {
        Objects.requireNonNull(waves);
    }

    /** {@return видимая область} */
    public ShorePlan visible() {
        return waves.visible();
    }

    /** {@return область знакового поля с запасом} */
    public ShorePlan field() {
        return waves.field();
    }

    /**
     * Общие пять Float32 полей, один ленивый байтовый кеш маски и один
     * составной путь. Не удерживает отдельные списки всех гребней.
     * @return консервативный резерв без внешних растров и общего индекса
     */
    public long scratchBytes() {
        return Math.addExact(waves.scratchBytes(), (long) field().width() * field().height());
    }
}
