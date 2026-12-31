package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.economy.Budget;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Preferences;
import java.awt.Cursor;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static com.kniazkov.war.ui.map.SwingRasterFixture.edt;

final class ComparisonGameFixture {
    static final Cell HOME = new Cell(3, 3);
    static final Cell FIELD = new Cell(6, 3);
    static final Cell ENEMY = new Cell(28, 28);
    static final int WIDTH = 1152;
    static final int HEIGHT = 600;
    private final GamePanel panel;
    private RasterDisplay raster;
    private final MapPage page;
    private final List<CommandRequest> sent = new ArrayList<>();

    ComparisonGameFixture(SessionPosition initial, String language) {
        this(initial, language, false);
    }

    static ComparisonGameFixture legacy(SessionPosition initial, String language) {
        return new ComparisonGameFixture(initial, language, true);
    }

    private ComparisonGameFixture(SessionPosition initial, String language, boolean legacy) {
        panel = new GamePanel();
        panel.configure(new Preferences(language, false, 100));
        panel.setSize(WIDTH, HEIGHT);
        raster = new RasterDisplay(panel::repaint);
        var position = state(initial);
        if (legacy) {
            var map = position.player().inspection().map();
            page = new MapPage(1, position, sent::add, new MapPage.Actions(() -> { }, panel::refresh, () -> { }),
                    new ClassicBackground(map, RoadSegment.on(map)));
        } else {
            page = new MapPage(1, position, sent::add, () -> { }, panel::refresh, () -> { });
        }
        page.useRaster(raster);
        panel.showPage(page);
        paint();
    }

    static GameState game(Optional<Side> human) {
        return game(human, false);
    }

    static GameState game(Optional<Side> human, boolean mountains) {
        return game(human, mountains, false);
    }

    static GameState game(Optional<Side> human, boolean mountains, boolean forest) {
        var builder = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, ENEMY)).terrain(new Cell(8, 8), Terrain.RIVER)
                .bridge(new Cell(8, 8)).terrain(new Cell(8, 9), Terrain.RIVER).road(new Cell(7, 8))
                .road(new Cell(9, 8)).terrain(new Cell(10, 10), Terrain.FOREST)
                .terrain(new Cell(13, 9), Terrain.HILLS).terrain(new Cell(14, 9), Terrain.HILLS);
        if (mountains) {
            for (int y = 6; y <= 7; y++) {
                for (int x = 11; x <= 12; x++) {
                    builder.terrain(new Cell(x, y), Terrain.MOUNTAINS);
                }
            }
        }
        if (forest) {
            // Реальный выбранный стек находится под кроной. Цель задания и
            // обычные клетки пути остаются игровыми, не экранной проекцией.
            builder.terrain(FIELD, Terrain.FOREST).terrain(new Cell(6, 4), Terrain.FOREST)
                    .terrain(new Cell(7, 4), Terrain.FOREST).terrain(new Cell(9, 5), Terrain.FOREST);
        }
        var unit = UnitCatalog.V1.spearman();
        var spec = new CastleSpec(35, List.of(unit));
        var world = new WorldState(builder.build(), Map.of(HOME, CastleState.starting(spec, Side.RED),
                ENEMY, CastleState.starting(spec, Side.BLUE)));
        world = world.troops().add(unit, Side.RED, FIELD).state();
        var ready = GameState.start(world, human, 17).settle(Side.RED).settle(Side.BLUE).refreshMovement();
        while (ready.turn().phase() == TurnPhase.ASSESSMENT) {
            ready = ready.finishAssessment(ready.turn().side().orElseThrow());
        }
        return ready;
    }

    private static MapState state(SessionPosition initial) {
        var screen = initial.screen();
        var game = initial.game();
        return new MapState(screen, 0, new Budget(0, 0), Map.of(), game.turn().side(),
                game.snapshot().observing(), ids -> screen.canIssueOrders());
    }

    BufferedImage paint() {
        var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            panel.paint(g);
        } finally {
            g.dispose();
        }
        return image;
    }

    void click(int x, int y) {
        paint();
        mouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON1);
        mouse(MouseEvent.MOUSE_RELEASED, x, y, MouseEvent.BUTTON1);
        mouse(MouseEvent.MOUSE_MOVED, 800, 490, MouseEvent.NOBUTTON);
    }

    void reconnect() throws Exception {
        var retired = new AtomicReference<RasterDisplay>();
        edt(() -> {
            var previous = raster;
            raster = new RasterDisplay(panel::repaint);
            page.useRaster(raster);
            previous.close();
            retired.set(previous);
            paint();
            return null;
        });
        RasterAssertions.terminated(retired.get());
    }

    void absentButton() {
        // Прежняя зона не должна менять фон, даже при клике и перемещении мыши.
        mouse(MouseEvent.MOUSE_MOVED, 1008, 378, MouseEvent.NOBUTTON);
        org.junit.jupiter.api.Assertions.assertEquals(Cursor.DEFAULT_CURSOR, panel.getCursor().getType());
        click(1008, 378);
    }

    void rightClick(int x, int y) {
        paint();
        mouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON3);
        mouse(MouseEvent.MOUSE_RELEASED, x, y, MouseEvent.BUTTON3);
    }

    void selectAndPan() {
        click(234, 126);
        click(940, 322);
        mouse(MouseEvent.MOUSE_PRESSED, 450, 306, MouseEvent.BUTTON1);
        mouse(MouseEvent.MOUSE_DRAGGED, 420, 286, MouseEvent.NOBUTTON);
        mouse(MouseEvent.MOUSE_RELEASED, 400, 277, MouseEvent.BUTTON1);
        mouse(MouseEvent.MOUSE_MOVED, 800, 490, MouseEvent.NOBUTTON);
    }

    private void mouse(int type, int x, int y, int button) {
        panel.dispatchEvent(new MouseEvent(panel, type, 0, 0, x, y, 1, false, button));
        paint();
    }

    List<CommandRequest> sent() {
        return List.copyOf(sent);
    }

    void present(SessionPosition next) {
        page.present(state(next), List.of(), panel::repaint, () -> { });
        paint();
    }

    RasterDisplay raster() {
        return raster;
    }

    void close() throws Exception {
        edt(() -> {
            page.closeGraphics();
            raster.close();
            return null;
        });
        SwingRasterFixture.eventually(raster::terminated);
    }
}
