package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.hill.HillField;
import com.kniazkov.war.ui.map.vector.hill.HillProjector;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

/** Реальное сохранение, продолжение и игровые последовательности не зависят от рисования карты. */
final class ScenePersistenceTest {
    private static final Cell HOME = new Cell(3, 3);
    private static final Cell ENEMY = new Cell(28, 28);
    private static final Cell BRIDGE = new Cell(8, 8);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-26T12:00:00Z"), ZoneOffset.UTC);
    private static final int LIMIT = 16 * 1024 * 1024;

    @TempDir
    Path root;

    @Test
    void savedBytesAndNextCombatRecruitmentAndDesertionDrawsMatchHeadlessAtAllSizes() throws IOException {
        for (int size : List.of(64, 128, 256)) {
            var game = game(size);
            var control = save(game, root.resolve("control-" + size));
            var before = game.snapshot();
            var meadow = paint(game);
            assertEquals(before, game.snapshot());
            var withDrawing = save(game, root.resolve("drawing-" + size));
            assertArrayEquals(control.map(), withDrawing.map());
            assertArrayEquals(control.position(), withDrawing.position());
            assertEquals(control.game().snapshot(), withDrawing.game().snapshot());
            assertNotSame(game.world().map(), withDrawing.game().world().map());
            var first = new LandscapeGeometry(game.world().map());
            var loaded = new LandscapeGeometry(withDrawing.game().world().map());
            assertEquals(first.fingerprint(), loaded.fingerprint());
            var reopened = meadow(withDrawing.game().world().map());
            assertEquals(meadow.figures(), reopened.figures());
            assertArrayEquals(meadow.pixels(), reopened.pixels());
            assertArrayEquals(meadow.heights(), reopened.heights());
            assertEquals(first.variation(BRIDGE, FigureLayer.BRIDGE, 1, 0),
                    loaded.variation(BRIDGE, FigureLayer.BRIDGE, 1, 0));
            compareRandom(control.game(), withDrawing.game());
        }
    }

    private static void compareRandom(GameState control, GameState drawing) {
        var a = control.snapshot().random();
        var b = drawing.snapshot().random();
        assertEquals(a.forCombat(RandomGenerator::nextLong), b.forCombat(RandomGenerator::nextLong));
        assertEquals(a.forRecruitment(RandomGenerator::nextLong), b.forRecruitment(RandomGenerator::nextLong));
        assertEquals(a.forDesertion(RandomGenerator::nextLong), b.forDesertion(RandomGenerator::nextLong));
    }

    private static GameState game(int size) {
        var map = new WorldMapBuilder(size).place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, ENEMY)).terrain(BRIDGE, Terrain.RIVER).bridge(BRIDGE)
                .road(new Cell(7, 8)).road(new Cell(9, 8)).terrain(new Cell(8, 9), Terrain.RIVER)
                .terrain(new Cell(10, 10), Terrain.FOREST).terrain(new Cell(11, 10), Terrain.HILLS)
                .terrain(new Cell(12, 10), Terrain.HILLS).terrain(new Cell(13, 10), Terrain.MOUNTAINS)
                .terrain(new Cell(13, 11), Terrain.MOUNTAINS).build();
        var spec = new CastleSpec(35, List.of(UnitCatalog.V1.spearman()));
        var world = new WorldState(map, Map.of(HOME, CastleState.starting(spec, Side.RED),
                ENEMY, CastleState.starting(spec, Side.BLUE)));
        world = world.troops().add(UnitCatalog.V1.knight(), Side.RED, new Cell(7, 7)).state();
        return GameState.start(world, Side.RED, 991);
    }

    private static Meadow paint(GameState game) {
        var view = new PositionInspection(game.world(), Side.RED);
        var landscape = new Landscape(view, RoadSegment.on(view.map()));
        var camera = new Camera(view.map().size(), BRIDGE);
        var area = new Rectangle(0, 0, 401, 287);
        camera.fit(area.width, area.height);
        var image = new BufferedImage(area.width, area.height, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            landscape.draw(g, camera, area, HOME);
            landscape.update(view);
            landscape.draw(g, camera, area, BRIDGE);
        } finally {
            g.dispose();
        }
        return meadow(view.map());
    }

    private static Meadow meadow(WorldMap map) {
        var prepared = ClassicScene.prepare(new ClassicBackground(map, RoadSegment.on(map)));
        var renderer = new BlockRasterizer(prepared.scene(), prepared.painter(), prepared.padding());
        var block = renderer.rasterize(0, 0, new RasterScale(1, 1));
        var hills = new HillField(prepared.scene().geometry());
        var projector = new HillProjector(hills);
        var projection = projector.project(projector.plan(new WorldBounds(10, 9, 13, 11)));
        double[] heights = {hills.elevation(414, 378), hills.elevation(450, 378), hills.maxHeight(),
                projection.sourceY(414, 378), projection.shade(414, 378)};
        return new Meadow(prepared.scene().figures(), MeadowRasterFixture.pixels(block.image()), heights);
    }

    private record Meadow(List<VectorFigure> figures, int[] pixels, double[] heights) {
    }

    private static Saved save(GameState game, Path folder) throws IOException {
        try (var files = GameDirectory.open(folder)) {
            var games = new SavedGames(files, "1.0", CLOCK);
            long number = games.create(game);
            try (var queue = games.open(number, SaveFailure::exit)) {
                return new Saved(files.readMap(number, LIMIT), files.readPosition(number, LIMIT),
                        queue.current().game());
            }
        }
    }

    private record Saved(byte[] map, byte[] position, GameState game) {
    }
}
