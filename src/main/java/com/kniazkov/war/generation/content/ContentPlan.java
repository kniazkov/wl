package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.generation.roads.RoadPlan;
import com.kniazkov.war.generation.roads.RoadResult;
import com.kniazkov.war.generation.roads.Shipping;
import com.kniazkov.war.generation.terrain.TerrainPlan;
import java.util.Arrays;
import java.util.SplittableRandom;

/** Один воспроизводимый розыгрыш населения и наград на каждую попытку построения дорог. */
public final class ContentPlan {
    private final RoadPlan roads;
    private final long[] seeds = new long[TerrainPlan.LIMIT];

    /**
     * Создаёт план без назначения цветов и без записи партии на диск.
     * @param game настройки новой партии
     * @param seed то же начальное значение, что у самостоятельного плана дорог
     */
    public ContentPlan(NewGame game, long seed) {
        roads = new RoadPlan(game, seed);
        var random = new SplittableRandom(seed ^ Long.MAX_VALUE);
        Arrays.setAll(seeds, index -> random.nextLong());
    }

    /** {@return исходный план дорог с той же нумерацией попыток} */
    public RoadPlan roads() {
        return roads;
    }

    /**
     * Формирует все варианты производства для последующего сравнения стартов.
     * @param number номер попытки от единицы до {@link TerrainPlan#LIMIT}
     * @return варианты одной карты или причина отказа без скрытого повтора
     * @throws IllegalArgumentException если номер вне серии
     */
    public ContentResult attempt(int number) {
        return switch (roads.attempt(number)) {
            case RoadResult.Rejected rejected -> new ContentResult.Rejected(rejected);
            case RoadResult.Ready ready -> populate(ready, new SplittableRandom(seeds[number - 1]));
        };
    }

    private ContentResult populate(RoadResult.Ready ready, SplittableRandom random) {
        var terrain = roads.placement().terrain();
        var shipping = Shipping.evaluate(ready);
        var towns = new Towns(ready, terrain.geography(), shipping);
        if (!towns.served()) {
            return ContentResult.Failure.ISLAND;
        }
        var rewards = new Rewards(random.split()).draw(ready.map().objects(Type.RUINS));
        var variants = towns.variants(random.split(), shipping.alternatives());
        if (variants.isEmpty()) {
            return ContentResult.Failure.PRODUCTION;
        }
        return new ContentResult.Ready(terrain.game(), ready, rewards, variants);
    }
}
