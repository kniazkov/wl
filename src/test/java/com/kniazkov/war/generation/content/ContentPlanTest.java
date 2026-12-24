package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.MapOptions.Density;
import com.kniazkov.war.core.newgame.MapOptions.Size;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.newgame.TerrainShares;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.generation.content.ContentResult.Ready;
import com.kniazkov.war.generation.content.ContentResult.Variant;
import com.kniazkov.war.generation.roads.RoadResult;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Итоговые списки и повторяемость розыгрыша на настоящих картах. */
final class ContentPlanTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    @ParameterizedTest
    @EnumSource(value = Geography.class, names = {"MAINLAND", "CONTINENTS", "ARCHIPELAGO"})
    void everyVariantCoversTheRosterAndKeepsIndependentRolls(Geography geography) {
        var plan = plan(geography, TerrainShares.DEFAULT, geography.ordinal());
        var ready = assertInstanceOf(Ready.class, plan.attempt(1));
        assertEquals(49, ready.roads().map().objects(Type.CASTLE).size());
        assertEquals(25, ready.ruins().size());
        assertThrows(UnsupportedOperationException.class, () -> ready.variants().clear());
        assertThrows(UnsupportedOperationException.class, () -> ready.variants().getFirst().castles().clear());
        for (int i = 0; i < ready.variants().size(); i++) {
            var variant = ready.variants().get(i);
            assertEquals(i, variant.startingElephants());
            checkProducts(ready, variant);
            checkGuards(ready, variant);
        }
    }

    @Test
    void continentalOutpostsAreNeutralAndOnlyTrainStrongTroopsAndShips() {
        var ready = assertInstanceOf(Ready.class, plan(Geography.CONTINENTS, TerrainShares.DEFAULT, 2).attempt(1));
        var land = ready.roads().placement().terrain().land();
        for (var variant : ready.variants()) {
            var islands = variant.castles().keySet().stream()
                    .filter(c -> land.areas().get(land.island(c).orElseThrow() - 1) * 10 <= land.land()).toList();
            assertEquals(2, islands.size());
            for (var cell : islands) {
                var list = variant.castles().get(cell).spec().products();
                assertFalse(ready.roads().placement().starts().contains(cell));
                assertTrue(list.contains(TYPES.ship()));
                assertTrue(list.size() == 3 || list.size() == 4);
                assertTrue(list.stream().allMatch(type -> type.battleOrder() >= 8));
            }
        }
    }

    @Test
    void waterlessPlainDoesNotProduceShips() {
        var terrain = new TerrainShares(100, 0, 0, 0);
        var ready = assertInstanceOf(Ready.class, plan(Geography.MAINLAND, terrain, 1).attempt(1));
        for (var variant : ready.variants()) {
            assertTrue(variant.castles().values().stream().noneMatch(c -> c.spec().products().contains(TYPES.ship())));
        }
    }

    @Test
    void noImplicitRetryWhenTerrainIsRejected() {
        var map = new MapOptions(Size.SMALL, Geography.CONTINENTS, new TerrainShares(70, 15, 0, 15),
                Density.HIGH, Density.HIGH);
        var plan = new ContentPlan(new NewGame(map, Side.RED, List.of(Side.RED, Side.BLUE)), 1151L);
        var cause = assertInstanceOf(RoadResult.Rejected.class, plan.roads().attempt(1));
        assertEquals(new ContentResult.Rejected(cause), plan.attempt(1));
        assertInstanceOf(Ready.class, plan.attempt(2));
        assertThrows(IllegalArgumentException.class, () -> plan.attempt(0));
        assertThrows(IllegalArgumentException.class, () -> plan.attempt(129));
    }

    @Test
    void changesOfHumanColorAndConcurrentAttemptsDoNotRerollPrizesOrArmies() throws Exception {
        var plan = plan(Geography.CONTINENTS, TerrainShares.DEFAULT, 2);
        var ready = assertInstanceOf(Ready.class, plan.attempt(1));
        var other = new ContentPlan(new NewGame(ready.game().map(), Side.BLACK, List.of(Side.GREEN, Side.BLACK)), 2);
        try (var pool = Executors.newFixedThreadPool(3)) {
            var repeated = pool.submit(() -> plan.attempt(1));
            var changed = pool.submit(() -> other.attempt(1));
            plan.attempt(2);
            for (var task : List.of(repeated, changed)) {
                var copy = assertInstanceOf(Ready.class, task.get());
                assertEquals(ready.variants(), copy.variants());
                assertEquals(ready.ruins(), copy.ruins());
                assertEquals(ready.roads().placement().starts(), copy.roads().placement().starts());
            }
        }
    }

    private ContentPlan plan(Geography geography, TerrainShares terrain, int seed) {
        var map = new MapOptions(Size.MEDIUM, geography, terrain, Density.MEDIUM, Density.MEDIUM);
        return new ContentPlan(new NewGame(map, Side.RED, List.of(Side.RED, Side.BLUE)), seed);
    }

    private void checkProducts(Ready ready, Variant variant) {
        var available = new HashSet<UnitType>();
        Set<Cell> elephants = new HashSet<>();
        assertEquals(ready.roads().map().objects(Type.CASTLE).size(), variant.castles().size());
        for (var entry : variant.castles().entrySet()) {
            var products = entry.getValue().spec().products();
            available.addAll(products);
            if (products.contains(TYPES.elephant())) {
                elephants.add(entry.getKey());
            }
            if (products.contains(TYPES.ship())) {
                assertFalse(ready.roads().map().shipExits(entry.getKey()).isEmpty());
            }
            assertTrue(products.size() <= 4);
            assertEquals(products.size(), Set.copyOf(products).size());
        }
        assertTrue(available.containsAll(TYPES.all().subList(0, 12)));
        assertTrue(elephants.size() == 1 || elephants.size() == 2);
        assertEquals(elephants.size() + 1, ready.variants().size());
        elephants.retainAll(ready.roads().placement().starts());
        assertEquals(variant.startingElephants(), elephants.size());
    }

    private void checkGuards(Ready ready, Variant variant) {
        int artifacts = 0;
        for (var entry : variant.castles().entrySet()) {
            var castle = entry.getValue();
            var first = ready.variants().getFirst().castles().get(entry.getKey());
            var spec = castle.spec();
            assertEquals(first.spec().tax(), spec.tax());
            assertEquals(first.fortification(), castle.fortification());
            assertEquals(first.spec().initialArtifact(), spec.initialArtifact());
            assertFalse(castle.garrison().contains(TYPES.ship()));
            if (ready.roads().placement().starts().contains(entry.getKey())) {
                assertEquals(List.of(TYPES.knight(), spec.startingCompanion()), castle.garrison());
                assertTrue(spec.initialArtifact().isEmpty());
            } else {
                assertTrue(castle.fortification() >= 1 && castle.fortification() <= 5);
                assertTrue(spec.products().containsAll(castle.garrison()));
                artifacts += spec.initialArtifact().isPresent() ? 1 : 0;
                for (UnitType type : spec.products()) {
                    int count = Collections.frequency(castle.garrison(), type);
                    assertTrue(type == TYPES.ship() || count >= 1 && count <= 3);
                }
            }
        }
        assertEquals((variant.castles().size() - ready.game().sides().size() + 2) / 4, artifacts);
    }
}
