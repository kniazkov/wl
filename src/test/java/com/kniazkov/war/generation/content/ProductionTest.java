package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Покрытие каталога, сохранение исходных пар и цена добавочного места. */
final class ProductionTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final List<UnitType> ALL = TYPES.all().subList(0, 12);
    private static final Vicinity NONE = new Vicinity(false, false, false);

    @Test
    void oneReplacementPreservesUniqueUnitsAndPrefersMatchingTerrain() {
        var drafts = new ArrayList<Draft>();
        for (int i = 0; i < ALL.size(); i++) {
            var type = i == 1 ? TYPES.spearman() : ALL.get(i);
            var area = i == 1 ? new Vicinity(true, false, false) : NONE;
            var town = new Town(new Cell(i, 0), false, false, false, area);
            drafts.add(new Draft(town, List.of(type), ALL));
        }
        var result = new Production(drafts, Map.of(), 1, 0, new SplittableRandom(3)).solve().orElseThrow();
        for (int i = 0; i < ALL.size(); i++) {
            assertEquals(List.of(ALL.get(i)), result.get(new Cell(i, 0)));
        }
    }

    @Test
    void eightPinnedPegasiRequireExactlyThreeExtraPlaces() {
        var drafts = new ArrayList<Draft>();
        var flights = new HashMap<Cell, UnitType>();
        for (int i = 0; i < 16; i++) {
            var town = new Town(new Cell(i, 0), i < 8, true, false, NONE);
            if (town.start()) {
                flights.put(town.cell(), TYPES.pegasus());
            }
            drafts.add(new Draft(town, List.of(TYPES.spearman()), ALL));
        }
        var result = new Production(drafts, flights, 1, 0, new SplittableRandom(1)).solve().orElseThrow();
        assertEquals(16, result.size());
        assertEquals(19, result.values().stream().mapToInt(List::size).sum());
        assertTrue(result.values().stream().flatMap(List::stream).toList().containsAll(ALL));
        assertTrue(result.values().stream().allMatch(list -> list.size() <= 3));
        for (var start : flights.keySet()) {
            assertTrue(result.get(start).contains(TYPES.pegasus()));
            assertFalse(result.get(start).contains(TYPES.elephant()));
        }
    }

    @Test
    void forcedMoveOfElephantsReleasesTheOldSlotForTheDisplacedType() {
        var drafts = new ArrayList<Draft>();
        for (int i = 0; i < ALL.size(); i++) {
            var town = new Town(new Cell(i, 0), i == 0, false, false, NONE);
            drafts.add(new Draft(town, List.of(ALL.get(i)), ALL));
        }
        var result = new Production(drafts, Map.of(), 1, 1, new SplittableRandom(5)).solve().orElseThrow();
        assertEquals(List.of(TYPES.elephant()), result.get(new Cell(0, 0)));
        assertEquals(List.of(TYPES.spearman()), result.get(new Cell(11, 0)));
        assertTrue(new Production(drafts, Map.of(), 2, 2, new SplittableRandom(5)).solve().isEmpty());
    }

    @Test
    void exactProbabilityIntervalsAndGuardStrengthThresholds() {
        assertEquals(List.of(20, 50, 25, 5), sizes(true, false, false));
        assertEquals(List.of(20, 50, 30, 0), sizes(true, true, false));
        assertEquals(List.of(50, 35, 12, 3), sizes(false, false, false));
        assertEquals(List.of(50, 35, 15, 0), sizes(false, true, false));
        assertEquals(List.of(0, 50, 50, 0), sizes(false, true, true));
        assertEquals(1, Garrisons.quantity(5, 5));
        assertEquals(2, Garrisons.quantity(6, 5));
        assertEquals(2, Garrisons.quantity(7, 7));
        assertEquals(3, Garrisons.quantity(8, 7));
    }

    private List<Integer> sizes(boolean start, boolean port, boolean island) {
        var town = new Town(new Cell(0, 0), start, port, island, NONE);
        int[] counts = new int[5];
        for (int roll = 0; roll < 100; roll++) {
            counts[town.slots(roll)]++;
        }
        return List.of(counts[1], counts[2], counts[3], counts[4]);
    }
}
