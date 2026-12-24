package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.MapOptions.Density;
import com.kniazkov.war.core.newgame.MapOptions.Size;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.newgame.TerrainShares;
import com.kniazkov.war.core.side.Side;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Материк с предельной долей гор и холмов, где прежде все замки попадали на юг. */
final class MountainDistrictsTest {
    @Test
    void bothSidesOfTheRangesHaveCastlesAndAccessToTheSameSeaAfterBridging() {
        var result = mainland();
        var placement = result.placement();
        assertEquals(List.of(49), placement.castlesByIsland());
        var districts = occupied(placement.map());
        assertEquals(List.of(1, 1, 2, 7, 16, 22), districts.stream().map(Set::size).sorted().toList());
        assertEquals(List.of(16, 22), districts.stream().filter(d -> d.stream().anyMatch(placement.starts()::contains))
                .map(Set::size).sorted().toList());

        var land = placement.terrain().land();
        var accessible = occupied(result.map());
        assertFalse(accessible.isEmpty());
        Set<Integer> common = new HashSet<>();
        for (var district : accessible) {
            var seas = district.stream().flatMap(c -> result.map().shipExits(c).stream())
                    .map(c -> land.waterBody(c).orElseThrow()).collect(Collectors.toSet());
            assertFalse(seas.isEmpty());
            if (common.isEmpty()) {
                common.addAll(seas);
            }
            common.retainAll(seas);
            assertFalse(common.isEmpty());
        }
    }

    @Test
    void southeastPassCarriesOneDiagonalWithBranchesToBothSouthernCastles() {
        var map = mainland().map();
        for (int step = 0; step < 4; step++) {
            assertTrue(map.hasRoad(new Cell(106 + step, 118 - step)));
            assertFalse(map.hasRoad(new Cell(107 + step, 118 - step)));
        }
        assertTrue(map.hasRoad(new Cell(105, 119)));
        assertTrue(map.hasRoad(new Cell(107, 119)));
        assertTrue(map.hasRoad(new Cell(111, 110)));
        assertFalse(map.hasRoad(new Cell(109, 110)));
    }

    private RoadResult.Ready mainland() {
        var map = new MapOptions(Size.MEDIUM, Geography.MAINLAND, new TerrainShares(35, 25, 25, 15),
                Density.MEDIUM, Density.MEDIUM);
        var plan = new RoadPlan(new NewGame(map, Side.RED, List.of(Side.RED, Side.BLUE)), 1L);
        return assertInstanceOf(RoadResult.Ready.class, plan.attempt(1));
    }

    // Обход по готовому снимку без служебных меток генератора. Охраняемые руины закрыты.
    private List<Set<Cell>> occupied(WorldMap map) {
        var remaining = map.objects(Type.CASTLE).stream().map(MapObject::origin).collect(Collectors.toSet());
        var districts = new ArrayList<Set<Cell>>();
        while (!remaining.isEmpty()) {
            var district = reachable(map, remaining.iterator().next());
            district.retainAll(remaining);
            remaining.removeAll(district);
            districts.add(district);
        }
        return districts;
    }

    private Set<Cell> reachable(WorldMap map, Cell first) {
        var seen = new HashSet<Cell>();
        var queue = new ArrayDeque<Cell>();
        seen.add(first);
        queue.add(first);
        while (!queue.isEmpty()) {
            var current = queue.removeFirst();
            for (var direction : Direction.values()) {
                var next = current.step(direction);
                if (map.contains(next) && map.hasGround(next)
                        && map.objectAt(next).filter(o -> o.type() == Type.RUINS).isEmpty()
                        && seen.add(next)) {
                    queue.addLast(next);
                }
            }
        }
        return seen;
    }
}
