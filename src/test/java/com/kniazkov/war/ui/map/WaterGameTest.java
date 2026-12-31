package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.MoveEvent;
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
import com.kniazkov.war.engine.turn.RoundProgress;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.storage.GameDirectory;
import com.kniazkov.war.ui.map.vector.RasterCache;
import java.awt.image.BufferedImage;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Настоящий GamePanel: спуск построенного корабля, команда и сохранение обоих режимов. */
final class WaterGameTest {
    private static final Cell HOME = new Cell(3, 3);
    private static final Cell PORT = new Cell(5, 4);
    private static final Cell TARGET = new Cell(7, 4);
    private static final Cell ENEMY = new Cell(28, 28);
    private static final int LIMIT = 16 * 1024 * 1024;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    @TempDir
    Path root;

    @Test
    void realPortReleaseAndWaterClickMinimapSaveReopenAndRandomRemainEqual() throws Exception {
        var game = readyShip();
        assertEquals(List.of(PORT), game.world().map().shipExits(HOME));
        assertTrue(MovementProfile.LAND.entryCost(game.world().map(), PORT).isEmpty());
        assertEquals(1, MovementProfile.SHIP.entryCost(game.world().map(), TARGET).orElseThrow());
        assertFalse(game.world().map().waterway(new Cell(8, 5)));
        compareGame(game, TARGET, new Cell(9, 4));
    }

    @Test
    void realShipCrossesRiverAndBridgeWithoutChangingRouteOrSavedState() throws Exception {
        var game = readyShip(true);
        var map = game.world().map();
        var river = new Cell(6, 4);
        var bridge = new Cell(7, 4);
        var target = new Cell(9, 4);
        assertEquals(Terrain.RIVER, map.terrain(river));
        assertEquals(Terrain.RIVER, map.terrain(bridge));
        assertTrue(map.waterway(bridge));
        assertEquals(1, MovementProfile.SHIP.entryCost(map, bridge).orElseThrow());
        assertTrue(MovementProfile.LAND.entryCost(map, river).isEmpty());
        assertEquals(1, MovementProfile.LAND.entryCost(map, bridge).orElseThrow());
        var events = compareGame(game, target, river);
        assertEquals(List.of(new MoveEvent.Walk(Side.RED, PORT, List.of(TYPES.ship()),
                List.of(river, bridge, new Cell(8, 4), target))), events);
    }

    private List<MoveEvent> compareGame(GameState game, Cell target, Cell visual) throws Exception {
        var control = play(game, root.resolve("classic"), false, target, visual);
        var vector = play(game, root.resolve("vector"), true, target, visual);
        assertArrayEquals(control.map(), vector.map());
        assertArrayEquals(control.position(), vector.position());
        assertEquals(control.snapshot(), vector.snapshot());
        assertEquals(control.events(), vector.events());
        return vector.events();
    }

    static GameState readyShip() {
        return readyShip(false);
    }

    private static GameState readyShip(boolean river) {
        var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, ENEMY));
        for (int x = 5; x <= 14; x++) {
            map.terrain(new Cell(x, 4), Terrain.WATER);
        }
        if (river) {
            // Единственный путь от выхода до открытой воды проходит
            // через три клетки реки, в том числе под прежним настилом.
            for (int x = 6; x <= 8; x++) {
                map.terrain(new Cell(x, 4), Terrain.RIVER);
            }
            map.bridge(new Cell(7, 4)).road(new Cell(7, 3)).road(new Cell(7, 5));
        }
        map.shipOutlet(HOME, PORT);
        var yard = new CastleSpec(40, List.of(TYPES.archer(), TYPES.ship()));
        var other = new CastleSpec(40, List.of(TYPES.archer()));
        var world = new WorldState(map.build(), Map.of(HOME, CastleState.starting(yard, Side.RED),
                ENEMY, CastleState.starting(other, Side.BLUE)));
        // Обычный заказ, затем настоящие переходы раундов, без искусственного
        // помещения корабля на выход. Не вмешиваемся в генератор партии.
        var game = redOrders(GameState.start(world, Side.RED, 17)).orderProduction(Side.RED, HOME, TYPES.ship());
        int duration = TYPES.ship().productionTime().orElseThrow();
        for (int i = 0; i < duration; i++) {
            game = redOrders(game.endTurn(Side.RED));
        }
        var stack = new com.kniazkov.war.engine.visibility.PositionInspection(game.world(), Side.RED)
                .ownStack(PORT).orElseThrow();
        assertEquals(1, stack.units().size());
        assertEquals(TYPES.ship(), stack.units().getFirst().type());
        return game;
    }

    private static GameState redOrders(GameState initial) {
        var game = initial;
        while (game.turn().phase() != TurnPhase.ORDERS || game.turn().side().orElseThrow() != Side.RED) {
            var side = game.turn().side();
            game = switch (game.turn().phase()) {
                case ORDERS -> game.endTurn(side.orElseThrow());
                case PRODUCTION_NOTICE ->
                        game.closeProductionNotice(game.snapshot().messages().production().getFirst());
                case RECRUITMENT_DECISION -> game.recruitment().decline(side.orElseThrow());
                default -> progress(game);
            };
        }
        return game;
    }

    private static GameState progress(GameState game) {
        var step = RoundProgress.INSTANCE.advance(game);
        assertEquals(CommandResult.Applied.INSTANCE, step.result());
        return step.state();
    }

    private static Played play(GameState game, Path directory, boolean vector, Cell target, Cell visual)
            throws Exception {
        List<MoveEvent> events;
        try (var files = GameDirectory.open(directory)) {
            var games = new SavedGames(files, "1.0", CLOCK);
            long number = games.create(game);
            try (var queue = games.open(number, SaveFailure::exit)) {
                var initial = queue.current();
                var before = files.readPosition(number, LIMIT);
                var page = edt(() -> vector ? new ComparisonGameFixture(initial, "ru")
                        : ComparisonGameFixture.legacy(initial, "ru"));
                try {
                    if (vector) {
                        compare(page, initial, visual);
                        assertArrayEquals(before, files.readPosition(number, LIMIT));
                    }
                    events = sail(queue, page, target);
                } finally {
                    page.close();
                }
            }
            try (var reopened = games.open(number, SaveFailure::exit)) {
                assertTrue(reopened.current().events().isEmpty());
                return new Played(files.readMap(number, LIMIT), files.readPosition(number, LIMIT),
                        reopened.current().game().snapshot(), events);
            }
        }
    }

    private static List<MoveEvent> sail(CommandQueue queue, ComparisonGameFixture page, Cell target)
            throws Exception {
        edt(() -> {
            page.click(PORT.x() * 36 + 18, PORT.y() * 36 + 18);
            page.click(target.x() * 36 + 18, target.y() * 36 + 18);
            return null;
        });
        var initial = queue.current();
        var unit = initial.screen().inspection().ownStack(PORT).orElseThrow().units().getFirst();
        var move = new FieldCommand.MoveTo(Set.of(unit.id()), target);
        assertEquals(List.of(new CommandRequest(initial.key(Side.RED), move)), page.sent());
        var applied = queue.commands(Side.RED).submit(page.sent().getFirst()).toCompletableFuture()
                .get(10, TimeUnit.SECONDS);
        assertTrue(applied.changed());
        assertEquals(target, queue.current().game().world().troops().location(unit.id()).orElseThrow());
        var events = queue.current().events();
        edt(() -> {
            page.present(queue.current());
            return null;
        });
        return events;
    }

    private static void compare(ComparisonGameFixture page, SessionPosition initial, Cell visual) throws Exception {
        var control = edt(() -> ComparisonGameFixture.legacy(initial, "ru"));
        try {
            var classic = edt(control::paint);
            awaitBackground(page);
            assertTrue(page.raster().usedBytes() > 0);
            assertEquals(0, page.raster().reservedBytes());
            var vector = edt(page::paint);
            compareMinimap(classic, vector);
            int x = visual.x() * 36 + 18;
            int y = visual.y() * 36 + 18;
            assertNotEquals(classic.getRGB(x, y), vector.getRGB(x, y));
            SwingRasterFixture.same(vector, edt(page::paint));
            SwingRasterFixture.same(classic, edt(control::paint));
            assertEquals(0, control.raster().usedBytes());
            page.reconnect();
            awaitBackground(page);
            SwingRasterFixture.same(vector, edt(page::paint));
        } finally {
            control.close();
        }
    }

    private static void awaitBackground(ComparisonGameFixture page) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(180);
        while (page.raster().activeCount() != 0 && System.nanoTime() < deadline) {
            assertTrue(page.raster().usedBytes() <= RasterCache.DEFAULT_BUDGET);
            TimeUnit.MILLISECONDS.sleep(10);
        }
        assertEquals(0, page.raster().activeCount());
    }

    private static void compareMinimap(BufferedImage classic, BufferedImage vector) {
        for (int y = 16; y < 362; y++) {
            for (int x = 880; x < 1136; x++) {
                assertEquals(classic.getRGB(x, y), vector.getRGB(x, y));
            }
        }
    }

    private record Played(byte[] map, byte[] position, GameSnapshot snapshot, List<MoveEvent> events) {
    }
}
