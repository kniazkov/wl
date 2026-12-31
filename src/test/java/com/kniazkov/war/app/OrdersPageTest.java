package com.kniazkov.war.app;

import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.command.CommandExecutor;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.map.MapPage;
import java.awt.EventQueue;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверки через реальные области щелчка минимального игрового экрана. */
final class OrdersPageTest extends MapPageTestSupport {
    private static final Cell HOME = new Cell(3, 3);
    private static final Cell ENEMY = new Cell(15, 10);
    private static final Cell FIELD = new Cell(6, 3);
    private final List<CommandRequest> sent = new ArrayList<>();
    private final BufferedImage screen = new BufferedImage(1152, 600, BufferedImage.TYPE_INT_RGB);
    private GamePanel panel;

    private SessionPosition scenario(int count) {
        return scenario(count, Side.RED);
    }

    private SessionPosition scenario(int count, Side human) {
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, ENEMY)).build();
        var type = UnitCatalog.V1.spearman();
        var spec = new CastleSpec(35, List.of(type));
        var world = new WorldState(map, Map.of(HOME, CastleState.starting(spec, Side.RED),
                ENEMY, CastleState.starting(spec, Side.BLUE)));
        for (int i = 0; i < count; i++) {
            world = world.troops().add(type, Side.RED, HOME).state();
        }
        world = world.troops().add(type, Side.RED, FIELD).state().economy().credit(Side.RED, 500);
        return new SessionPosition(GameState.start(world, human, 17).settle(Side.RED).settle(Side.BLUE)
                .refreshMovement().finishAssessment(human == Side.BLUE ? Side.RED : Side.BLUE));
    }

    private MapPage open(SessionPosition start) {
        panel = new GamePanel();
        panel.setSize(1152, 600);
        var page = new MapPage(1, MapLoader.state(start), sent::add, () -> { }, panel::refresh, () -> { });
        attachBackground(page, panel);
        panel.showPage(page);
        return page;
    }

    @Test
    void smallerDetachmentKeepsSelectionAfterInspectionAndJoiningFriendlyStack() throws Exception {
        var start = scenario(2);
        var picked = start.forPlayer(Side.RED).inspection().ownStack(HOME).orElseThrow().units().getLast();
        EventQueue.invokeAndWait(() -> {
            var page = open(start);
            click(150, 150);
            click(52, 555);
            mouse(551, 370, MouseEvent.BUTTON3);
            click(228, 120);
            assertEquals(1, sent.size());
            var move = new FieldCommand.MoveTo(Set.of(picked.id()), FIELD);
            assertEquals(new CommandRequest(start.key(Side.RED), move), sent.getFirst());
            var result = CommandExecutor.INSTANCE.execute(start.game(), Side.RED, move);
            var next = start.next(result.state());
            page.present(MapLoader.state(next), result.events(), panel::repaint, () -> { });
            click(1090, 566);
            assertEquals(1, sent.size());
            page.skip();
            click(268, 120);
            assertEquals(new CommandRequest(next.key(Side.RED),
                    new FieldCommand.MoveTo(Set.of(picked.id()), new Cell(7, 3))), sent.getLast());
        });
    }

    @Test
    void selectionFromLargeGarrisonRequiresOneToEightAndBlocksBackground() throws Exception {
        var start = scenario(12);
        EventQueue.invokeAndWait(() -> {
            open(start);
            click(120, 124);
            click(432, 511);
            for (int i = 0; i < 9; i++) {
                click(67 + 104 * (i % 8), 133 + 96 * (i / 8));
            }
            click(432, 511);
            assertTrue(sent.isEmpty());
            click(67, 229);
            click(432, 511);
            click(229, 120);
            var move = assertInstanceOf(FieldCommand.MoveTo.class, sent.getFirst().command());
            assertEquals(8, move.units().size());
            assertEquals(FIELD, move.target());
        });
    }

    @Test
    void rightClickDeselectsThenManagesCastleAndBlockingGuardsAgainstDoubleSubmission() throws Exception {
        var start = scenario(2);
        EventQueue.invokeAndWait(() -> {
            var page = open(start);
            click(120, 120);
            mouse(120, 120, MouseEvent.BUTTON3);
            mouse(120, 120, MouseEvent.BUTTON3);
            click(240, 289);
            var order = assertInstanceOf(CastleCommand.Production.class, sent.getFirst().command());
            assertEquals(HOME, order.castle());
            assertEquals(UnitCatalog.V1.spearman(), order.product().orElseThrow());
            page.commandsBlocked(true);
            click(240, 289);
            click(1090, 566);
            assertEquals(1, sent.size());
            page.commandsBlocked(false);
            page.back();
            click(1090, 566);
            assertEquals(EndTurn.INSTANCE, sent.getLast().command());
        });
    }

    @Test
    void liveSessionLetsRedComputerFinishBeforeBlueHuman() throws Exception {
        var start = scenario(2, Side.BLUE);
        var ready = new CountDownLatch(1);
        var failure = new AtomicReference<Exception>();
        var match = new AtomicReference<Match>();
        try (var queue = new CommandQueue(start.game(), snapshot -> { }, SaveFailure::exit);
             var subscription = queue.positions(Side.BLUE).subscribe(Runnable::run, player -> {
                 if (player.canIssueOrders()) {
                     ready.countDown();
                 }
             })) {
            EventQueue.invokeAndWait(() -> {
                panel = new GamePanel();
                panel.setSize(1152, 600);
                var game = new Match(1, queue, panel, () -> { }, () -> { }, failure::set);
                match.set(game);
                game.resume();
                for (int i = 0; i < 3; i++) {
                    click(1095, 440);
                }
            });
            try {
                assertTrue(ready.await(20, TimeUnit.SECONDS));
                assertNull(failure.get());
                var red = queue.current().forPlayer(Side.RED);
                assertTrue(red.inspection().ownCastle(HOME).orElseThrow().order().isPresent());
                assertTrue(!red.inspection().ownOrders().isEmpty());
                assertEquals(1, red.round());
            } finally {
                EventQueue.invokeAndWait(match.get()::close);
            }
        }
    }

    @Test
    void changingTheSelectionCannotSilentlyConfirmTheOriginalAttack() throws Exception {
        var before = scenario(1).game();
        var field = new Cell(12, 10);
        var first = before.world().troops().add(UnitCatalog.V1.spearman(), Side.RED, field);
        var second = first.state().troops().add(UnitCatalog.V1.archer(), Side.RED, field);
        var ready = before.pickups().afterEvent(Side.RED, second.state(), List.of());
        var approach = new FieldCommand.MoveTo(Set.of(first.id(), second.id()), ENEMY);
        var next = CommandExecutor.INSTANCE.execute(ready, Side.RED, approach);
        var start = new SessionPosition(next.state());
        assertTrue(start.forPlayer(Side.RED).inspection().ownOrders().getFirst().order().goal().awaiting());
        EventQueue.invokeAndWait(() -> {
            open(start);
            click(52, 555);
            click(923, 485);
            assertTrue(sent.isEmpty());
            click(923, 485);
            assertEquals(List.of(new CommandRequest(start.key(Side.RED), FieldCommand.Go.INSTANCE)), sent);
        });
    }

    @Test
    void twoClicksOnEmptySpaceShowThenCloseTheResultAndKeepTheSurvivor() throws Exception {
        var before = scenario(1).game();
        var target = new Cell(9, 3);
        var red = before.world().troops().add(UnitCatalog.V1.dragon(), Side.RED, new Cell(8, 3));
        var blue = red.state().troops().add(UnitCatalog.V1.spearman(), Side.BLUE, target);
        var start = new SessionPosition(before.pickups().afterEvent(Side.RED, blue.state(), List.of()));
        EventQueue.invokeAndWait(() -> {
            var page = open(start);
            click(306, 126);
            click(342, 126);
            var result = CommandExecutor.INSTANCE.execute(start.game(), Side.RED, sent.getFirst().command());
            var next = start.next(result.state(), result.events());
            var closed = new ArrayList<Boolean>();
            page.present(MapLoader.state(next), result.events(), panel::repaint, () -> closed.add(true));
            click(1090, 566);
            page.back();
            click(360, 110);
            assertTrue(closed.isEmpty());
            assertEquals(1, sent.size());
            click(360, 110);
            assertEquals(List.of(true), closed);
            assertEquals(1, sent.size());
            click(378, 126);
            assertEquals(new CommandRequest(next.key(Side.RED),
                    new FieldCommand.MoveTo(Set.of(red.id()), new Cell(10, 3))), sent.getLast());
        });
    }

    private void click(int x, int y) {
        mouse(x, y, MouseEvent.BUTTON1);
    }

    private void mouse(int x, int y, int button) {
        var graphics = screen.createGraphics();
        try {
            panel.paint(graphics);
            for (int id : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
                panel.dispatchEvent(new MouseEvent(panel, id, 0, 0, x, y, 1, false, button));
                panel.paint(graphics);
            }
        } finally {
            graphics.dispose();
        }
    }
}
