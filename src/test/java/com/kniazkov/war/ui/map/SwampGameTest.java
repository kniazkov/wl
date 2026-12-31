package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.river.RiverLandscape;
import com.kniazkov.war.ui.map.vector.swamp.SwampLandscape;
import com.kniazkov.war.ui.map.vector.swamp.SwampMaterial;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.awt.Point;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.kniazkov.war.ui.map.SwingRasterFixture.edt;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Декоративная лужица на суше не меняет команды, очки хода и байты партии. */
final class SwampGameTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell HOME = new Cell(3, 3);
    private static final Cell ENEMY = new Cell(28, 28);
    private static final Cell SPEAR = new Cell(5, 5);
    private static final Cell ORC = new Cell(5, 7);
    private static final Cell BOAT = new Cell(10, 5);
    private static final Cell SPEAR_TARGET = new Cell(6, 5);
    private static final Cell ORC_TARGET = new Cell(6, 7);
    private static final Cell BOAT_TARGET = new Cell(11, 5);
    private static final int LIMIT = 16 * 1024 * 1024;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-31T07:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path root;

    @Test
    void publicNewMapAndInternalLegacyKeepLandWaterCommandsAndSavedBytes() throws Exception {
        var game = game();
        var map = game.world().map();
        assertEquals(4, MovementProfile.of(TYPES, TYPES.spearman()).entryCost(map, SPEAR_TARGET).orElseThrow());
        assertEquals(2, MovementProfile.of(TYPES, TYPES.orc()).entryCost(map, ORC_TARGET).orElseThrow());
        assertFalse(map.waterway(SPEAR_TARGET));
        assertTrue(MovementProfile.SHIP.entryCost(map, SPEAR_TARGET).isEmpty());
        assertTrue(MovementProfile.SHIP.entryCost(map, ORC_TARGET).isEmpty());
        assertEquals(1, MovementProfile.SHIP.entryCost(map, BOAT_TARGET).orElseThrow());
        var actual = play(game, root.resolve("new"), true);
        var legacy = play(game, root.resolve("legacy"), false);
        assertArrayEquals(legacy.map(), actual.map());
        assertArrayEquals(legacy.position(), actual.position());
        assertEquals(legacy.snapshot(), actual.snapshot());
        assertArrayEquals(legacy.minimap(), actual.minimap());
    }

    static GameState game() {
        var b = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, ENEMY));
        for (int y = 4; y <= 8; y++) {
            for (int x = 6; x <= 8; x++) {
                b.terrain(new Cell(x, y), Terrain.SWAMP);
            }
            for (int x = 10; x <= 13; x++) {
                b.terrain(new Cell(x, y), Terrain.WATER);
            }
        }
        var spec = new CastleSpec(35, List.of(TYPES.spearman(), TYPES.orc()));
        var world = new WorldState(b.build(), Map.of(HOME, CastleState.starting(spec, Side.RED),
                ENEMY, CastleState.starting(spec, Side.BLUE)));
        world = world.troops().add(TYPES.spearman(), Side.RED, SPEAR).state();
        world = world.troops().add(TYPES.orc(), Side.RED, ORC).state();
        world = world.troops().add(TYPES.ship(), Side.RED, BOAT).state();
        var ready = GameState.start(world, Side.RED, 17).settle(Side.RED).settle(Side.BLUE).refreshMovement();
        while (ready.turn().phase() == TurnPhase.ASSESSMENT) {
            ready = ready.finishAssessment(ready.turn().side().orElseThrow());
        }
        return ready;
    }

    private static Point pool(GameState game, Cell cell) {
        var geometry = new LandscapeGeometry(game.world().map());
        var swamp = new SwampLandscape(geometry, new RiverLandscape(geometry));
        int left = cell.x() * 36;
        int top = cell.y() * 36;
        var fields = swamp.region(new ShorePlan(left, top, left + 36, top + 36));
        Point point = new Point(left + 18, top + 18);
        float max = 0;
        for (int y = top + 2; y < top + 34; y++) {
            for (int x = left + 2; x < left + 34; x++) {
                float pools = fields.at(SwampMaterial.POOLS, x, y);
                if (pools > max) {
                    point = new Point(x, y);
                    max = pools;
                }
            }
        }
        assertTrue(max > .1, "В клетке имеется декоративная лужица");
        return point;
    }

    private static Played play(GameState game, Path directory, boolean vector) throws Exception {
        try (var files = GameDirectory.open(directory)) {
            var games = new SavedGames(files, "1.0", CLOCK);
            long number = games.create(game);
            int[] minimap;
            try (var queue = games.open(number, SaveFailure::exit)) {
                var current = queue.current();
                var before = files.readPosition(number, LIMIT);
                var page = edt(() -> vector ? new ComparisonGameFixture(current, "ru")
                        : ComparisonGameFixture.legacy(current, "ru"));
                try {
                    if (vector) {
                        await(page);
                    }
                    assertArrayEquals(before, files.readPosition(number, LIMIT));
                    minimap = edt(page::paint).getRGB(880, 16, 256, 346, null, 0, 256);
                    move(queue, page, SPEAR, SPEAR_TARGET, pool(game, SPEAR_TARGET));
                    move(queue, page, ORC, ORC_TARGET, pool(game, ORC_TARGET));
                    move(queue, page, BOAT, BOAT_TARGET, new Point(BOAT_TARGET.x() * 36 + 18,
                            BOAT_TARGET.y() * 36 + 18));
                } finally {
                    page.close();
                }
            }
            try (var reopened = games.open(number, SaveFailure::exit)) {
                return new Played(files.readMap(number, LIMIT), files.readPosition(number, LIMIT),
                        reopened.current().game().snapshot(), minimap);
            }
        }
    }

    static void await(ComparisonGameFixture page) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(180);
        while (!RasterAssertions.settled(page.raster()) && System.nanoTime() < deadline) {
            TimeUnit.MILLISECONDS.sleep(10);
        }
        assertTrue(RasterAssertions.settled(page.raster()));
    }

    private static void move(CommandQueue queue, ComparisonGameFixture page, Cell origin, Cell target, Point pixel)
            throws Exception {
        var current = queue.current();
        var unit = current.screen().inspection().ownStack(origin).orElseThrow().units().getFirst();
        int count = page.sent().size();
        int before = current.game().world().unit(unit.id()).orElseThrow().remainingMovement();
        edt(() -> {
            // После прихода камера следует за отрядом; возвращаемся к мировому началу.
            page.click(881, 17);
            page.rightClick(4 * 36 + 18, 9 * 36 + 18);
            page.click(origin.x() * 36 + 18, origin.y() * 36 + 18);
            page.click(pixel.x, pixel.y);
            return null;
        });
        var move = new FieldCommand.MoveTo(Set.of(unit.id()), target);
        assertEquals(new CommandRequest(current.key(Side.RED), move), page.sent().get(count));
        assertEquals(count + 1, page.sent().size());
        assertTrue(queue.commands(Side.RED).submit(page.sent().get(count)).toCompletableFuture()
                .get(10, TimeUnit.SECONDS).changed());
        assertEquals(target, queue.current().game().world().troops().location(unit.id()).orElseThrow());
        int cost = MovementProfile.of(TYPES, unit.type()).entryCost(current.game().world().map(), target).orElseThrow();
        assertEquals(before - cost, queue.current().game().world().unit(unit.id()).orElseThrow().remainingMovement());
        edt(() -> {
            page.present(queue.current());
            return null;
        });
    }

    private record Played(byte[] map, byte[] position, GameSnapshot snapshot, int[] minimap) {
    }
}
