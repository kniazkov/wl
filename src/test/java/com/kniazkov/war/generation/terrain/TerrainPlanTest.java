package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.MapOptions.Density;
import com.kniazkov.war.core.newgame.MapOptions.Size;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.newgame.TerrainShares;
import com.kniazkov.war.core.side.Side;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Площади, жеребьёвки и независимость одной попытки от другой. */
final class TerrainPlanTest {
    @Test
    void exactTileCountsUseTableOrderForTies() {
        var standard = TerrainBudget.calculate(options(Size.SMALL, Geography.RANDOM, TerrainShares.DEFAULT));
        assertEquals(new TerrainBudget(2048, 1024, 410, 614), standard);
        assertEquals(103, standard.hills());
        assertEquals(64, standard.swamps());
        assertEquals(64, standard.rivers());
        var tied = options(Size.SMALL, Geography.CONTINENTS, new TerrainShares(40, 30, 15, 15));
        assertEquals(new TerrainBudget(1639, 1229, 614, 614), TerrainBudget.calculate(tied));
    }

    @Test
    void densitiesUseActualLandAndRoundHalfUp() {
        var small = options(Size.SMALL, Geography.ARCHIPELAGO, TerrainShares.DEFAULT);
        assertEquals(new ObjectCounts(16, 8, 1, 1), ObjectCounts.calculate(small, 3136));
        var medium = options(Size.MEDIUM, Geography.RANDOM, TerrainShares.DEFAULT);
        assertEquals(new ObjectCounts(75, 13, 2, 2), ObjectCounts.calculate(medium, 12800));
        assertEquals(new ObjectCounts(75, 12, 2, 2), ObjectCounts.calculate(medium, 12799));
        var large = options(Size.LARGE, Geography.MAINLAND, new TerrainShares(100, 0, 0, 0));
        assertEquals(new ObjectCounts(384, 64, 4, 3), ObjectCounts.calculate(large, 65536));
        assertThrows(IllegalArgumentException.class, () -> ObjectCounts.calculate(large, 65537));
    }

    @Test
    void noDrawForManualOrOnlyPossibleGeography() {
        var source = new Draws();
        for (int water : List.of(0, 5)) {
            var shares = new TerrainShares(100 - water, water, 0, 0);
            var fixed = new TerrainPlan(game(Geography.RANDOM, shares), source);
            assertEquals(Geography.MAINLAND, fixed.geography());
        }
        var archipelago = new TerrainPlan(game(Geography.ARCHIPELAGO, TerrainShares.DEFAULT), source);
        assertEquals(Geography.ARCHIPELAGO, archipelago.geography());
        assertEquals(0, archipelago.continents());
        assertTrue(source.bounds.isEmpty());
    }

    @Test
    void onlyAvailableTypesEnterTheLotteryAndItsResultSurvivesRetries() {
        for (int water : List.of(10, 20, 25, 50)) {
            var source = new Draws(1, 2);
            var plan = new TerrainPlan(game(Geography.RANDOM, new TerrainShares(100 - water, water, 0, 0)), source);
            assertEquals(Geography.CONTINENTS, plan.geography());
            assertEquals(4, plan.continents());
            plan.attempt(1);
            plan.attempt(2);
            plan.attempt(128);
            assertEquals(List.of(water < 25 ? 2 : 3, 3), source.bounds);
            assertEquals(128, source.seeds);
        }
    }

    @Test
    void manualContinentsDrawOnlyTheirNumber() {
        for (int value = 0; value < 3; value++) {
            var source = new Draws(value);
            var plan = new TerrainPlan(game(Geography.CONTINENTS, TerrainShares.DEFAULT), source);
            assertEquals(value + 2, plan.continents());
            assertEquals(List.of(3), source.bounds);
        }
    }

    @Test
    void attemptsAreNumberedBeforeSubmissionAndCanBeReproduced() throws Exception {
        var plan = new TerrainPlan(game(Geography.ARCHIPELAGO, TerrainShares.DEFAULT), 3L);
        assertEquals(8, plan.batchSize());
        assertThrows(IllegalArgumentException.class, () -> plan.attempt(0));
        assertThrows(IllegalArgumentException.class, () -> plan.attempt(129));
        var expected = assertInstanceOf(TerrainResult.Ready.class, plan.attempt(1));
        try (var pool = Executors.newFixedThreadPool(3)) {
            var later = pool.submit(() -> plan.attempt(8));
            var first = pool.submit(() -> plan.attempt(1));
            later.get();
            var actual = assertInstanceOf(TerrainResult.Ready.class, first.get());
            assertEquals(expected.passes(), actual.passes());
            assertEquals(expected.land().areas(), actual.land().areas());
            for (int index = 0; index < 4096; index++) {
                Cell cell = new Cell(index % 64, index / 64);
                assertEquals(expected.map().terrain(cell), actual.map().terrain(cell));
            }
        }
    }

    private static MapOptions options(Size size, Geography type, TerrainShares shares) {
        return new MapOptions(size, type, shares, Density.HIGH, Density.LOW);
    }

    private static NewGame game(Geography type, TerrainShares shares) {
        return new NewGame(options(Size.SMALL, type, shares), Side.GREEN, List.of(Side.GREEN, Side.BLUE));
    }

    /** Считает отдельно жеребьёвки и подготовку начальных значений. */
    private static final class Draws implements RandomGenerator {
        private final int[] choices;
        private final List<Integer> bounds = new ArrayList<>();
        private long seeds;

        private Draws(int... choices) {
            this.choices = choices.clone();
        }

        @Override
        public long nextLong() {
            return ++seeds;
        }

        @Override
        public int nextInt(int bound) {
            bounds.add(bound);
            return choices[bounds.size() - 1];
        }
    }
}
