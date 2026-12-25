package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.generation.balance.BalanceResult.Failure;
import com.kniazkov.war.generation.content.ContentResult.Castle;
import com.kniazkov.war.generation.content.ContentResult.Variant;
import com.kniazkov.war.generation.validation.Landmasses;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Независимость воздушного и морского пути. Чужой старт и непобедимый город не дают транспорта. */
final class AccessTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell LEFT = new Cell(29, 30);
    private static final Cell RIGHT = new Cell(32, 30);
    private static final Cell NEUTRAL = new Cell(12, 5);
    private static final Castle SPEARS = new Castle(new CastleSpec(30, List.of(TYPES.spearman())), 1,
            List.of(TYPES.knight(), TYPES.spearman()));
    private static final Castle PORT = new Castle(new CastleSpec(33, List.of(TYPES.griffin(), TYPES.ship())), 1,
            List.of(TYPES.knight(), TYPES.griffin()));
    private static final Castle FLYERS = new Castle(new CastleSpec(34, List.of(TYPES.griffin())), 1,
            List.of(TYPES.knight(), TYPES.griffin()));

    @Test
    void flightDoesNotReplaceTheMissingReturnFerry() {
        var board = new Board(divide(Terrain.WATER).build());
        assertEquals(Optional.of(Failure.ONE_WAY), access(board, Map.of(LEFT, PORT, RIGHT, FLYERS)).check());
        assertTrue(access(board, Map.of(LEFT, PORT, RIGHT, PORT)).check().isEmpty());
    }

    @Test
    void cannotUseProductionOfAnOpponentOnTheFarSideOfTheRange() {
        var board = new Board(divide(Terrain.MOUNTAINS).build());
        assertEquals(Optional.of(Failure.EXIT), access(board, Map.of(LEFT, SPEARS, RIGHT, FLYERS)).check());
        assertTrue(access(board, Map.of(LEFT, FLYERS, RIGHT, FLYERS)).check().isEmpty());
    }

    @Test
    void exitRequiresTwoFundedWavesWithDifferentPositionsAndNoBorrowedPegasus() {
        var board = new Board(divide(Terrain.MOUNTAINS).place(new MapObject(Type.CASTLE, NEUTRAL)).build());
        var target = new Castle(new CastleSpec(30, List.of(TYPES.pegasus())), 5,
                List.of(TYPES.pegasus(), TYPES.pegasus()));
        var result = access(board, Map.of(LEFT, SPEARS, RIGHT, FLYERS, NEUTRAL, target));
        assertTrue(result.check().isEmpty());
        var siege = result.exits().getFirst().getFirst();
        assertEquals(TYPES.spearman(), siege.type());
        assertEquals(2, siege.routes().size());
        assertEquals(2, siege.routes().stream().map(List::getLast).distinct().count());
        assertTrue(siege.attackRound() >= 17 + siege.waitRounds());
        assertTrue(siege.chance().compareTo(Assaults.HALF) >= 0);
        assertFalse(siege.routes().getLast().contains(siege.routes().getFirst().getLast()));
    }

    @Test
    void inaccessibleProductionCannotBeUsedToCaptureItsOwnCastle() {
        var board = new Board(divide(Terrain.MOUNTAINS).place(new MapObject(Type.CASTLE, NEUTRAL)).build());
        var target = new Castle(new CastleSpec(30, List.of(TYPES.pegasus(), TYPES.catapult())), 5,
                List.of(TYPES.pegasus(), TYPES.pegasus(), TYPES.pegasus(),
                        TYPES.catapult(), TYPES.catapult(), TYPES.catapult()));
        var result = access(board, Map.of(LEFT, SPEARS, RIGHT, FLYERS, NEUTRAL, target));
        assertEquals(Optional.of(Failure.EXIT), result.check());
    }

    private WorldMapBuilder divide(Terrain barrier) {
        var builder = new WorldMapBuilder(64).place(new MapObject(Type.CASTLE, LEFT))
                .place(new MapObject(Type.CASTLE, RIGHT));
        for (int y = 0; y < 64; y++) {
            builder.terrain(new Cell(31, y), barrier);
        }
        return builder;
    }

    private Access access(Board board, Map<Cell, Castle> castles) {
        var districts = new Districts(board, new Landmasses(board.map));
        return new Access(board, districts, List.of(LEFT, RIGHT), new Variant(0, castles));
    }
}
