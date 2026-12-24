package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.generation.placement.PlacementPlan;
import com.kniazkov.war.generation.placement.PlacementResult;
import com.kniazkov.war.generation.terrain.TerrainPlan;
import java.util.Arrays;
import java.util.SplittableRandom;

/** Порядок вызовов и число рабочих потоков не влияют на выбор соседей и маршрутов. */
public final class RoadPlan {
    private final PlacementPlan placement;
    private final long[] seeds = new long[TerrainPlan.LIMIT];

    /**
     * Сохраняет последовательности рельефа и расстановки. Дороги получают отдельную жеребьёвку.
     * @param game настройки новой партии
     * @param seed общее начальное значение для всех этапов
     */
    public RoadPlan(NewGame game, long seed) {
        placement = new PlacementPlan(game, seed);
        var random = new SplittableRandom(seed ^ Long.MIN_VALUE);
        Arrays.setAll(seeds, index -> random.nextLong());
    }

    /** {@return план расстановки для тех же номеров попыток} */
    public PlacementPlan placement() {
        return placement;
    }

    /**
     * Строит сеть, не изменяя исходные объекты и местность. Не повторяет отклонённую попытку.
     * @param number номер от единицы до {@link TerrainPlan#LIMIT}
     * @return снимок с сетью или исходная причина отказа
     */
    public RoadResult attempt(int number) {
        var result = placement.attempt(number);
        if (result instanceof PlacementResult.Ready ready) {
            return new Roads(ready, new SplittableRandom(seeds[number - 1])).build();
        }
        return new RoadResult.Rejected(result);
    }
}
