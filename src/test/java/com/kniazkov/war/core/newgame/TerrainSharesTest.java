package com.kniazkov.war.core.newgame;

import com.kniazkov.war.core.newgame.TerrainShares.Group;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Проверка всех допустимых положений четырёх регуляторов. */
final class TerrainSharesTest {
    @Test
    void adjustsInTableOrderSkippingLimits() {
        var original = new TerrainShares(40, 20, 25, 15);
        assertEquals(new TerrainShares(35, 25, 25, 15), original.adjust(Group.WATER, 25));
        assertEquals(new TerrainShares(35, 30, 20, 15), original.adjust(Group.WATER, 30));
        assertEquals(new TerrainShares(35, 35, 20, 10), original.adjust(Group.WATER, 35));
        var limited = new TerrainShares(30, 30, 25, 15);
        assertEquals(new TerrainShares(30, 40, 20, 10), limited.adjust(Group.WATER, 40));
        assertEquals(new TerrainShares(100, 0, 0, 0), limited.adjust(Group.PLAINS, 100));
    }

    @Test
    void everyLegalTargetIsReachableWithoutChangingTheSum() {
        for (int water = 0; water <= 50; water += 5) {
            for (int mountains = 0; mountains <= 25; mountains += 5) {
                for (int forest = 0; forest <= Math.min(25, 70 - water - mountains); forest += 5) {
                    check(new TerrainShares(100 - water - mountains - forest, water, mountains, forest));
                }
            }
        }
    }

    @Test
    void refusesInvalidSharesAndImpossibleManualGeography() {
        assertThrows(IllegalArgumentException.class, () -> new TerrainShares(50, 25, 10, 10));
        assertThrows(IllegalArgumentException.class, () -> new TerrainShares(25, 25, 25, 25));
        assertThrows(IllegalArgumentException.class, () -> new TerrainShares(45, 55, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new TerrainShares(42, 33, 10, 15));
        assertThrows(IllegalArgumentException.class, () -> TerrainShares.DEFAULT.adjust(Group.FORESTS, 30));
        assertThrows(IllegalArgumentException.class, () -> TerrainShares.DEFAULT.adjust(Group.PLAINS, 101));
        assertThrows(IllegalArgumentException.class, () -> new MapOptions(MapOptions.Size.MEDIUM,
                Geography.CONTINENTS, new TerrainShares(100, 0, 0, 0), MapOptions.Density.LOW, MapOptions.Density.LOW));
    }

    private void check(TerrainShares current) {
        for (Group group : Group.values()) {
            for (int target = group.minimum(); target <= group.maximum(); target += TerrainShares.STEP) {
                TerrainShares updated = current.adjust(group, target);
                assertEquals(target, updated.share(group));
                assertEquals(100, updated.plains() + updated.water() + updated.mountains() + updated.forests());
                if (target == current.share(group)) {
                    assertEquals(current, updated);
                }
            }
        }
    }
}
