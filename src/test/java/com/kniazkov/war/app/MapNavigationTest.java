package com.kniazkov.war.app;

import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Preferences;
import com.kniazkov.war.ui.map.MapPage;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.EventQueue;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Жесты на игровой панели с перерисовкой между событиями и настоящим выделенным отрядом. */
final class MapNavigationTest extends MapPageTestSupport {
    private static final Cell HOME = new Cell(3, 3);
    private static final Cell FIELD = new Cell(6, 3);
    private static final Cell ENEMY = new Cell(15, 10);
    private final List<CommandRequest> sent = new ArrayList<>();
    private GamePanel panel;
    private MapPage page;
    private BufferedImage screen;
    private SessionPosition start;
    private int scale;

    private void open(int factor) {
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, ENEMY))
                .place(new MapObject(MapObject.Type.TEMPLE, new Cell(9, 6)))
                .road(new Cell(12, 8)).build();
        var type = UnitCatalog.V1.spearman();
        var spec = new CastleSpec(35, List.of(type));
        var world = new WorldState(map, Map.of(HOME, CastleState.starting(spec, Side.RED),
                ENEMY, CastleState.starting(spec, Side.BLUE)));
        world = world.troops().add(type, Side.RED, FIELD).state();
        world = world.troops().add(type, Side.BLUE, new Cell(11, 6)).state();
        start = new SessionPosition(GameState.start(world, Side.RED, 17).settle(Side.RED).settle(Side.BLUE)
                .refreshMovement().finishAssessment(Side.BLUE));
        scale = factor;
        panel = new GamePanel();
        panel.configure(new Preferences("ru", false, 100 * scale));
        panel.setSize(1152 * scale, 600 * scale);
        screen = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        page = new MapPage(1, MapLoader.state(start), sent::add, () -> { }, panel::refresh, () -> { });
        attachBackground(page, panel);
        panel.showPage(page);
        paint();
    }

    @Test
    void dragOnRoadKeepsSelectionAndTracksThePointerBetweenTiles() throws Exception {
        EventQueue.invokeAndWait(() -> {
            open(1);
            click(234, 126);
            press(450, 306);
            drag(420, 286);
            assertEquals(Cursor.MOVE_CURSOR, panel.getCursor().getType());
            release(400, 277);
            assertTrue(sent.isEmpty());
            assertEquals(Color.WHITE.getRGB(), screen.getRGB(886, 19));
            click(280, 157);
            expectMove(9, 5);
        });
    }

    @Test
    void draggingFromAnArmyCastleOrTempleDoesNotPanOrSendOrders() throws Exception {
        EventQueue.invokeAndWait(() -> {
            open(1);
            click(234, 126);
            for (var site : List.of(new Cell(4, 4), FIELD, ENEMY, new Cell(11, 6), new Cell(9, 6))) {
                press(site.x() * 36 + 18, site.y() * 36 + 18);
                drag(50, 39);
                release(50, 39);
                assertTrue(sent.isEmpty());
            }
            click(280, 157);
            expectMove(7, 4);
        });
    }

    @Test
    void neitherHittingTheEdgeNorReturningToTheOriginRestoresAClick() throws Exception {
        EventQueue.invokeAndWait(() -> {
            open(1);
            click(234, 126);
            press(440, 290);
            drag(507, 372);
            release(507, 372);
            press(440, 290);
            drag(423, 288);
            release(440, 290);
            assertTrue(sent.isEmpty());
            press(280, 157);
            drag(282, 158);
            release(281, 158);
            expectMove(7, 4);
        });
    }

    @Test
    void scaleAndReleasingOverTheBottomBarKeepTheOriginalCapture() throws Exception {
        EventQueue.invokeAndWait(() -> {
            open(2);
            click(234, 126);
            press(450, 306);
            drag(356, 250);
            release(356, 535);
            assertTrue(sent.isEmpty());
            click(280, 157);
            expectMove(10, 4);
        });
    }

    @Test
    void minimapStillCentersImmediatelyAndDoesNotOrderMovement() throws Exception {
        EventQueue.invokeAndWait(() -> {
            open(1);
            click(234, 126);
            press(916, 50);
            drag(1000, 148);
            release(1000, 148);
            assertTrue(sent.isEmpty());
            click(432, 252);
            expectMove(30, 33);
        });
    }

    @Test
    void allCastleCornersOpenIdenticalSelectionAndMinimapStillUsesWorldCoordinates() throws Exception {
        EventQueue.invokeAndWait(() -> open(1));
        readyBackground();
        EventQueue.invokeAndWait(() -> {
            paint();
            int[] expected = null;
            for (var cell : List.of(HOME, new Cell(4, 3), new Cell(3, 4), new Cell(4, 4))) {
                click(cell.x() * 36 + 18, cell.y() * 36 + 18);
                var pixels = screen.getRGB(0, 0, screen.getWidth(), screen.getHeight(), null, 0, screen.getWidth());
                if (expected == null) {
                    expected = pixels;
                } else {
                    assertArrayEquals(expected, pixels);
                }
                assertTrue(sent.isEmpty());
                page.back();
                paint();
            }
            click(234, 126);
            press(916, 50);
            drag(1000, 148);
            release(1000, 148);
            assertTrue(sent.isEmpty());
            click(432, 252);
            expectMove(30, 33);
        });
    }

    @Test
    void openingCastleBlocksDragAndRefreshingCancelsTheCapture() throws Exception {
        EventQueue.invokeAndWait(() -> {
            open(1);
            click(126, 126);
            press(742, 390);
            drag(600, 270);
            release(600, 270);
            page.back();
            paint();
            click(234, 126);
            press(721, 390);
            panel.refresh();
            paint();
            drag(600, 270);
            release(600, 270);
            assertEquals(Color.WHITE.getRGB(), screen.getRGB(880, 16));
            assertTrue(sent.isEmpty());
            click(280, 157);
            expectMove(7, 4);
        });
    }

    private void expectMove(int x, int y) {
        var unit = start.forPlayer(Side.RED).inspection().ownStack(FIELD).orElseThrow().units().getFirst();
        var move = new FieldCommand.MoveTo(Set.of(unit.id()), new Cell(x, y));
        assertEquals(List.of(new CommandRequest(start.key(Side.RED), move)), sent);
    }

    private void paint() {
        var g = screen.createGraphics();
        try {
            panel.paint(g);
        } finally {
            g.dispose();
        }
    }

    private void click(int x, int y) {
        press(x, y);
        release(x, y);
    }

    private void press(int x, int y) {
        mouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON1);
    }

    private void drag(int x, int y) {
        mouse(MouseEvent.MOUSE_DRAGGED, x, y, MouseEvent.NOBUTTON);
    }

    private void release(int x, int y) {
        mouse(MouseEvent.MOUSE_RELEASED, x, y, MouseEvent.BUTTON1);
    }

    private void mouse(int action, int x, int y, int button) {
        panel.dispatchEvent(new MouseEvent(panel, action, 0, 0, x * scale, y * scale, 1, false, button));
        paint();
    }
}
