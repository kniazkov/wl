package com.kniazkov.war.generation.placement;

import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.generation.terrain.TerrainPlan;
import com.kniazkov.war.generation.terrain.TerrainResult;
import java.util.Arrays;
import java.util.SplittableRandom;

/** Независимые расстановки на рельефе той же нумерованной попытки. Не создаёт партию или файлы. */
public final class PlacementPlan {
    private final TerrainPlan terrain;
    private final int players;
    private final long[] seeds = new long[TerrainPlan.LIMIT];

    /**
     * Готовит отдельные последовательности для мест и рельефа. Цвета на них не влияют.
     * @param game принятые настройки и участники
     * @param seed то же значение, что для самостоятельного построения рельефа
     */
    public PlacementPlan(NewGame game, long seed) {
        terrain = new TerrainPlan(game, seed);
        players = game.sides().size();
        var random = new SplittableRandom(~seed);
        Arrays.setAll(seeds, index -> random.nextLong());
    }

    /** {@return исходный план с выбранной географией и размером серии} */
    public TerrainPlan terrain() {
        return terrain;
    }

    /**
     * Строит рельеф и расставляет объекты без скрытых повторов. Допускает одновременные вызовы.
     * @param number номер попытки от единицы до {@link TerrainPlan#LIMIT}
     * @return снимок с предварительными стартами или причина отказа
     */
    public PlacementResult attempt(int number) {
        return switch (terrain.attempt(number)) {
            case TerrainResult.Failure failure -> new PlacementResult.Rejected(failure);
            case TerrainResult.Ready ready -> place(ready, number);
        };
    }

    PlacementResult place(TerrainResult.Ready ready, int number) {
        var board = new Board(ready, new SplittableRandom(seeds[number - 1]));
        var castles = new Castles(board, terrain.geography());
        if (!castles.place(players)) {
            return PlacementResult.Failure.CASTLES;
        }
        int sea = castles.sharedSea();
        var counts = ready.objects();
        var ruins = new Ruins(board, new Access(board, sea));
        if (!ruins.place(counts.ruins())) {
            return PlacementResult.Failure.RUINS;
        }
        var buildings = new Buildings(board);
        buildings.survey(new Access(board, sea));
        var missing = buildings.place(counts.temples(), counts.libraries());
        var starts = board.starts.stream().map(board::cell).toList();
        return new PlacementResult.Ready(ready, board.snapshot(), starts, castles.counts(), missing);
    }
}
