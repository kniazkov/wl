package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Соседство у стен, реальные стыки дорог и жеребьёвка местных групп. */
final class NetworkTest {
    @Test
    void groupSizesNeverLeaveOneUnpaired() {
        var random = new SplittableRandom(9L);
        for (int i = 0; i < 64; i++) {
            assertEquals(2, Roads.drawSize(2, random));
            assertEquals(3, Roads.drawSize(3, random));
            assertTrue(Set.of(2, 4).contains(Roads.drawSize(4, random)));
            assertTrue(Set.of(2, 3).contains(Roads.drawSize(5, random)));
            assertTrue(Set.of(2, 3, 4).contains(Roads.drawSize(6, random)));
        }
    }

    @Test
    void diagonalContactIsOneTrunkEvenWhenTheGroupsShareManyRoadTiles() {
        var builder = new WorldMapBuilder(64);
        builder.place(castle(4, 5)).place(castle(12, 5)).place(castle(9, 9)).place(castle(17, 9));
        var grid = new RoadGrid(builder.build());
        int[] groups = {1, 1, 2, 2};
        for (int x = 6; x <= 11; x++) {
            grid.roads[grid.index(new Cell(x, 6))] = true;
            grid.roads[grid.index(new Cell(x + 5, 9))] = true;
        }
        var before = new Network(grid, groups, 2);
        assertTrue(before.separate(1, 2));
        assertEquals(0, before.trunks());
        grid.roads[grid.index(new Cell(10, 7))] = true;
        grid.roads[grid.index(new Cell(11, 8))] = true;
        var after = new Network(grid, groups, 2);
        assertFalse(after.separate(1, 2));
        assertEquals(1, after.trunks());
        assertEquals(1, after.connected(2));
        grid.roads[grid.index(new Cell(10, 8))] = true;
        assertEquals(1, new Network(grid, groups, 2).trunks());
    }

    @Test
    void passingRoadServesUngroupedCastleEvenAtCornerOfItsRing() {
        var builder = new WorldMapBuilder(64);
        builder.place(castle(0, 0)).place(castle(5, 5)).place(castle(62, 62));
        var grid = new RoadGrid(builder.build());
        grid.roads[grid.index(new Cell(2, 2))] = true;
        grid.roads[grid.index(new Cell(61, 61))] = true;
        var network = new Network(grid, new int[3], 0);
        assertEquals(List.of(new Cell(5, 5)), network.isolated());
    }

    @Test
    void neighborRankingLooksBeyondInitialSearchRadius() {
        var builder = new WorldMapBuilder(64);
        builder.place(castle(0, 0)).place(castle(61, 61)).place(castle(0, 62));
        var grid = new RoadGrid(builder.build());
        var random = new SplittableRandom(11L);
        var choices = new Neighbors(grid, new RoadSearch(grid, random), random);
        var best = choices.nearest(new int[3], 0, null);
        assertEquals(118, best.cost());
        assertEquals(59, best.length());
        choices.reject(best);
        var alternative = choices.nearest(new int[3], 0, null);
        assertFalse(Set.of(best.from(), best.to()).equals(Set.of(alternative.from(), alternative.to())));
    }

    private MapObject castle(int x, int y) {
        return new MapObject(Type.CASTLE, new Cell(x, y));
    }
}
