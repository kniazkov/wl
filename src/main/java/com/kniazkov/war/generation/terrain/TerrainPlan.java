package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.NewGame;
import java.util.Arrays;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

/** Неизменяемый план одной новой партии. Все попытки получают свои номера до начала работы. */
public final class TerrainPlan {
    /** Верхняя граница числа попыток на всю генерацию, включая отказы при построении рельефа. */
    public static final int LIMIT = 128;

    private final NewGame game;
    private final Geography geography;
    private final int continents;
    private final TerrainBudget budget;
    private final long[] seeds = new long[LIMIT];

    /**
     * Разыгрывает географию и готовит независимые начальные значения для всех серий.
     * @param game снимок настроек
     * @param seed начальное значение генерации карты
     */
    public TerrainPlan(NewGame game, long seed) {
        this(game, new SplittableRandom(seed));
    }

    TerrainPlan(NewGame game, RandomGenerator random) {
        this.game = game;
        geography = choose(game.map(), random);
        continents = geography == Geography.CONTINENTS ? 2 + random.nextInt(3) : 0;
        budget = TerrainBudget.calculate(game.map());
        Arrays.setAll(seeds, index -> random.nextLong());
    }

    /** {@return принятые настройки, в том числе исходный выбор географии} */
    public NewGame game() {
        return game;
    }

    /** {@return фактический тип карты после жеребьёвки} */
    public Geography geography() {
        return geography;
    }

    /** {@return число континентов от двух до четырёх, для остальных типов ноль} */
    public int continents() {
        return continents;
    }

    /** {@return точные площади для каждой попытки} */
    public TerrainBudget budget() {
        return budget;
    }

    /** {@return число независимых вариантов для сравнения в одной серии} */
    public int batchSize() {
        return switch (game.map().size()) {
            case SMALL -> 8;
            case MEDIUM -> 4;
            case LARGE -> 2;
        };
    }

    /**
     * Строит исходный рельеф до размещения объектов. Не изменяет другие попытки и не запускает повтор.
     * @param number номер попытки от единицы до {@link #LIMIT}
     * @return результат или причина отбраковки рельефа
     * @throws IllegalArgumentException если номер за пределами плана
     */
    public TerrainResult attempt(int number) {
        if (number < 1 || number > LIMIT) {
            throw new IllegalArgumentException("Недопустимый номер попытки");
        }
        return new Landscape(this, new SplittableRandom(seeds[number - 1])).build();
    }

    private static Geography choose(MapOptions options, RandomGenerator random) {
        if (options.geography() != Geography.RANDOM) {
            return options.geography();
        }
        var allowed = Arrays.stream(Geography.values())
                .filter(type -> type != Geography.RANDOM && type.available(options.shares())).toList();
        return allowed.size() == 1 ? allowed.getFirst() : allowed.get(random.nextInt(allowed.size()));
    }
}
