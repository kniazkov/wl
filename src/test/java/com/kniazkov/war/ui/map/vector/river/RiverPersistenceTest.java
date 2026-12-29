package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Настоящая карта с одно- и двухклеточным мостом после штатного открытия партии. */
final class RiverPersistenceTest {
    private static final Cell HOME = new Cell(3, 3);
    private static final Cell ENEMY = new Cell(28, 28);
    private static final int LIMIT = 16 * 1024 * 1024;

    @TempDir
    Path root;

    @Test
    void mapReopensWithExactRiverAndUnchangedPositionAndRandom() throws IOException {
        var map = RiverCases.mixed().place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, ENEMY)).build();
        var spec = new CastleSpec(40, List.of(UnitCatalog.V1.spearman()));
        var world = new WorldState(map, Map.of(HOME, CastleState.starting(spec, Side.RED),
                ENEMY, CastleState.starting(spec, Side.BLUE)));
        var game = GameState.start(world, Side.RED, 17);
        var before = game.snapshot();
        var geometry = RiverCases.geometry(map);
        try (var files = GameDirectory.open(root)) {
            var clock = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
            var games = new SavedGames(files, "1.0", clock);
            long number = games.create(game);
            var mapBytes = files.readMap(number, LIMIT);
            var position = files.readPosition(number, LIMIT);
            try (var queue = games.open(number, SaveFailure::exit)) {
                var loaded = queue.current().game();
                assertNotSame(map, loaded.world().map());
                assertEquals(before, loaded.snapshot());
                var river = RiverCases.geometry(loaded.world().map());
                compare(geometry, river);
                for (var cell : List.of(new Cell(30, 12), new Cell(31, 12), new Cell(30, 15))) {
                    assertTrue(loaded.world().map().waterway(cell));
                    assertTrue(loaded.world().map().hasBridge(cell));
                    assertEquals(geometry.topology().connections(cell), river.topology().connections(cell));
                }
                assertArrayEquals(mapBytes, files.readMap(number, LIMIT));
                assertArrayEquals(position, files.readPosition(number, LIMIT));
            }
        }
    }

    private static void compare(RiverGeometry first, RiverGeometry second) {
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                var cell = new Cell(x, y);
                assertEquals(first.topology().connections(cell), second.topology().connections(cell));
                assertEquals(first.topology().mouths(cell), second.topology().mouths(cell));
                assertEquals(first.topology().partner(cell), second.topology().partner(cell));
                assertEquals(first.sample(x * 36 + 18, y * 36 + 18), second.sample(x * 36 + 18, y * 36 + 18));
            }
        }
    }
}
