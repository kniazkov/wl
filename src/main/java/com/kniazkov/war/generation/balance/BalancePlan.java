package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.generation.content.ContentPlan;
import com.kniazkov.war.generation.terrain.TerrainPlan;
import java.util.SplittableRandom;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

/** Серии независимых попыток одной партии с фиксированной географией и отдельной жеребьёвкой. */
public final class BalancePlan {
    private final TerrainPlan terrain;
    private final long seed;
    private final IntFunction<Attempt> attempt;

    /**
     * Готовит все начальные значения до первой попытки.
     * @param game выбор игрока
     * @param seed начальное значение генератора карты
     */
    public BalancePlan(NewGame game, long seed) {
        var content = new ContentPlan(game, seed);
        terrain = content.roads().placement().terrain();
        this.seed = seed;
        attempt = number -> Review.check(number, content.attempt(number));
    }

    BalancePlan(TerrainPlan terrain, long seed, IntFunction<Attempt> attempt) {
        this.terrain = terrain;
        this.seed = seed;
        this.attempt = attempt;
    }

    /** {@return план местности, общий для всех серий} */
    public TerrainPlan terrain() {
        return terrain;
    }

    /** {@return итог последовательной генерации без записи файлов} */
    public BalanceResult generate() {
        return generate(Runnable::run, ignored -> { }, () -> false);
    }

    /**
     * Выполняет серии на предоставленном исполнителе. Вызывающий поток дожидается результатов
     * в порядке номеров. В нём же вызывается обработчик прогресса.
     * @param executor рабочие потоки, независимые от вызывающего
     * @param progress число учтённых попыток от начала генерации
     * @param cancelled запрос отмены до передачи готовой карты приложению
     * @return выбранная расстановка, отмена или причина исчерпания всех попыток
     */
    public BalanceResult generate(Executor executor, IntConsumer progress, BooleanSupplier cancelled) {
        var refusals = new Refusals();
        int count = 0;
        while (count < TerrainPlan.LIMIT) {
            if (cancelled.getAsBoolean()) {
                return new BalanceResult.Cancelled(count, terrain.game());
            }
            var batch = IntStream.rangeClosed(count + 1, count + terrain.batchSize())
                    .mapToObj(i -> CompletableFuture.supplyAsync(() -> attempt.apply(i), executor)).toList();
            var selection = new Selection();
            for (var task : batch) {
                switch (task.join()) {
                    case Attempt.Rejected rejected -> refusals.add(rejected.reason());
                    case Attempt.Accepted accepted -> accepted.candidates().forEach(selection::include);
                }
                progress.accept(++count);
                if (cancelled.getAsBoolean()) {
                    batch.forEach(future -> future.cancel(false));
                    return new BalanceResult.Cancelled(count, terrain.game());
                }
            }
            var winner = selection.choose(count, new SplittableRandom(seed ^ 0x74bc21e359a8406dL));
            if (winner.isPresent()) {
                return winner.orElseThrow();
            }
        }
        return new BalanceResult.Failed(count, terrain.game(), refusals.main(), refusals.frequency());
    }
}
