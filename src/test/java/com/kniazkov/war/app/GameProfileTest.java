package com.kniazkov.war.app;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.DirectoryBusyException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сборка профиля из компонентов приложения и возобновление между двумя выплатами. */
final class GameProfileTest {
    @Test
    void opensAProfileBeforePayrollAndKeepsTheFirstPaymentAcrossRestarts(@TempDir Path root) throws IOException {
        var red = new Cell(1, 1);
        var blue = new Cell(40, 40);
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, red))
                .place(new MapObject(MapObject.Type.CASTLE, blue))
                .build();
        var spec = new CastleSpec(35, List.of(UnitCatalog.V1.spearman()));
        var world = new WorldState(map, Map.of(red, CastleState.starting(spec, Side.RED),
                blue, CastleState.starting(spec, Side.BLUE)));
        var game = GameState.start(world, Side.BLUE, 72);
        long number;
        try (var profile = GameProfile.open(root)) {
            assertEquals(root.toRealPath(), profile.root());
            assertThrows(DirectoryBusyException.class, () -> GameProfile.open(root));
            number = profile.games().create(game);
            try (var session = profile.games().open(number, SaveFailure::exit)) {
                assertEquals(game.snapshot(), session.current().game().snapshot());
                assertTrue(session.advance(session.current()).toCompletableFuture().join().changed());
            }
        }
        try (var profile = GameProfile.open(root);
             var session = profile.games().open(number, SaveFailure::exit)) {
            var entry = profile.games().list().getFirst();
            assertEquals(Main.version(), entry.application().orElseThrow());
            assertTrue(entry.details().orElseThrow().active().isEmpty());
            assertEquals(game.settle(Side.RED).snapshot(), session.current().game().snapshot());
        }
    }
}
