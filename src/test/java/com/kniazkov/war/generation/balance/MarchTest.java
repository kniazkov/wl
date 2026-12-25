package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.generation.balance.BalanceResult.Timing;
import com.kniazkov.war.generation.content.ContentResult.Castle;
import com.kniazkov.war.generation.content.ContentResult.Variant;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** На подход к стенам и на сам штурм действуют разные ограничения. */
final class MarchTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell HOME = new Cell(0, 0);
    private static final Cell RIVAL = new Cell(27, 0);

    @Test
    void attackReservesTwoPointsEvenForThePassenger() {
        assertEquals(1, March.attack(10, 12, 12));
        assertEquals(2, March.attack(11, 12, 12));
        assertEquals(1, March.attack(12, 16, 16));
        assertEquals(2, March.attack(12, 16, 12));
        assertEquals(2, March.attack(26, 16, 12));
        assertEquals(3, March.attack(27, 16, 12));
    }

    @Test
    void plainShortRoadAndContinuousRoadMatchAllThreeReferenceApproaches() {
        assertEquals(3, routes(0).approach(TYPES.spearman()));
        assertEquals(3, routes(6).approach(TYPES.griffin()));
        assertEquals(2, routes(25).approach(TYPES.spearman()));
    }

    @Test
    void onlyAnActualStartingFlyerCanCrossTheWaterOrReachEarlyRuins() {
        var builder = castles().place(new MapObject(Type.RUINS, new Cell(7, 0)));
        for (int y = 0; y < 64; y++) {
            builder.terrain(new Cell(3, y), Terrain.WATER);
        }
        var paths = paths(builder);
        assertEquals(Board.NEVER, paths.approach(TYPES.catapult()));
        assertEquals(4, paths.approach(TYPES.pegasus()));
        assertFalse(paths.earlyRuins(TYPES.catapult()));
        assertTrue(paths.earlyRuins(TYPES.pegasus()));
    }

    @Test
    void revisitingTheSameTempleDoesNotIncreaseStrengthTwice() {
        var builder = castles().place(new MapObject(Type.TEMPLE, new Cell(4, 1)));
        var target = new Cell(6, 0);
        builder.place(new MapObject(Type.CASTLE, target));
        var pair = new Castle(new CastleSpec(32, List.of(TYPES.spearman())), 1,
                List.of(TYPES.knight(), TYPES.spearman()));
        var defenders = new Castle(new CastleSpec(32, List.of(TYPES.archer())), 3,
                List.of(TYPES.archer(), TYPES.archer()));
        var variant = new Variant(0, Map.of(HOME, pair, target, defenders));
        var plain = castles().place(new MapObject(Type.CASTLE, target));
        assertEquals(Timing.of(1, Board.NEVER), paths(plain).targets(variant).get(target));
        assertEquals(Timing.of(1, 1), paths(builder).targets(variant).get(target));
        var board = new Board(builder.build());
        var march = new March(board);
        march.search(HOME, MovementProfile.LAND, 12);
        var times = march.assaults(board.index(new Cell(5, 0)), 12, 12);
        assertEquals(2, times.length);
        assertEquals(1, times[1]);
    }

    @Test
    void expensiveStepBurnsTheRemainderAndGuardsBlockFlight() {
        var builder = castles();
        for (int y = 0; y < 64; y++) {
            builder.terrain(new Cell(4, y), Terrain.FOREST);
        }
        builder.road(new Cell(2, 0)).place(new MapObject(Type.RUINS, new Cell(5, 0)));
        var board = new Board(builder.build());
        var march = new March(board);
        march.search(HOME, MovementProfile.LAND, 6);
        assertEquals(12, march.spent(board.index(new Cell(4, 0))));
        march.search(HOME, MovementProfile.FLIGHT, 16);
        assertEquals(Board.NEVER, march.spent(board.index(new Cell(5, 0))));
    }

    private Approaches routes(int length) {
        var builder = castles();
        for (int x = 2; x < 2 + length; x++) {
            builder.road(new Cell(x, 1));
        }
        return paths(builder);
    }

    private WorldMapBuilder castles() {
        return new WorldMapBuilder(64).place(new MapObject(Type.CASTLE, HOME))
                .place(new MapObject(Type.CASTLE, RIVAL));
    }

    private Approaches paths(WorldMapBuilder builder) {
        var board = new Board(builder.build());
        return new Approaches(board, new March(board), HOME, List.of(HOME, RIVAL));
    }
}
