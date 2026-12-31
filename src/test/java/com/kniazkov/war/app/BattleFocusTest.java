package com.kniazkov.war.app;

import com.kniazkov.war.core.command.FieldCommand.MoveTo;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.command.CommandExecutor;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.map.MapPage;
import com.kniazkov.war.ui.map.RasterAssertions;
import com.kniazkov.war.ui.map.RasterDisplay;
import java.awt.EventQueue;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Приказы мышью после подтверждения результата. Корабль и десант могут остаться на разных клетках. */
final class BattleFocusTest {
    private static final Cell FROM = new Cell(8, 3);
    private static final Cell TO = new Cell(9, 3);
    private static final Cell NEXT = new Cell(10, 3);
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private final GamePanel panel = new GamePanel();
    private final List<CommandRequest> sent = new ArrayList<>();

    private WorldState world(boolean ruins) {
        var home = new Cell(3, 3);
        var enemy = new Cell(20, 20);
        var builder = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, home))
                .place(new MapObject(MapObject.Type.CASTLE, enemy));
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        var castles = Map.of(home, CastleState.starting(spec, Side.RED), enemy, CastleState.starting(spec, Side.BLUE));
        if (ruins) {
            var map = builder.place(new MapObject(MapObject.Type.RUINS, TO)).build();
            var guard = new RuinsSpec(TYPES.wizard(), new UnitsReward(TYPES.wizard(), 1));
            return new WorldState(map, castles, Map.of(TO, guard));
        }
        var water = builder.terrain(FROM, Terrain.WATER).terrain(new Cell(8, 4), Terrain.WATER).build();
        var ship = new WorldState(water, castles).troops().add(TYPES.ship(), Side.RED, FROM);
        return ship.state().troops().add(TYPES.spearman(), Side.BLUE, TO).state();
    }

    @Test
    void afterLandingOnlyTheLandingPartyGetsTheNextOrder() throws Exception {
        var troop = world(false).troops().add(TYPES.cavalry(), Side.RED, FROM);
        battle(troop.state());
        assertEquals(2, sent.size());
        assertEquals(new MoveTo(Set.of(troop.id()), NEXT), sent.getLast().command());
    }

    @Test
    void exhaustedLandingPartyDoesNotSelectTheShipLeftBehind() throws Exception {
        var troop = world(false).troops().add(TYPES.cavalry(), Side.RED, FROM);
        battle(troop.state().withRemainingMovement(troop.id(), 2));
        assertEquals(1, sent.size());
    }

    @Test
    void ruinsSelectNeitherCompanionsNorRecruitsAfterClosingTheReward() throws Exception {
        var hero = world(true).troops().add(TYPES.knight(), Side.RED, FROM);
        var companion = hero.state().troops().add(TYPES.cavalry(), Side.RED, FROM);
        battle(companion.state());
        assertEquals(1, sent.size());
    }

    private void battle(WorldState world) throws Exception {
        var game = GameState.start(world, Side.RED, 17).settle(Side.RED).settle(Side.BLUE)
                .refreshMovement().finishAssessment(Side.BLUE);
        var start = new SessionPosition(game.pickups().afterEvent(Side.RED, world, List.of()));
        var raster = new AtomicReference<RasterDisplay>();
        EventQueue.invokeAndWait(() -> {
            panel.setSize(1152, 600);
            var page = new MapPage(1, MapLoader.state(start), sent::add, () -> { }, panel::refresh, () -> { });
            raster.set(new RasterDisplay(panel::repaint));
            page.useRaster(raster.get());
            panel.showPage(page);
            try {
                click(FROM);
                click(TO);
                var result = CommandExecutor.INSTANCE.execute(start.game(), Side.RED, sent.getFirst().command());
                assertEquals(CommandResult.Applied.INSTANCE, result.result());
                var next = start.next(result.state(), result.events());
                page.present(MapLoader.state(next), next.events(), panel::repaint, () -> { });
                page.skip();
                if (world.ruins().specs().containsKey(TO)) {
                    var closed = CommandExecutor.INSTANCE.execute(next.game(), Side.RED,
                            GameCommand.CLOSE_REWARD);
                    assertEquals(CommandResult.Applied.INSTANCE, closed.result());
                    page.present(MapLoader.state(next.next(closed.state())), List.of(), panel::repaint, () -> { });
                }
                click(NEXT);
            } finally {
                page.closeGraphics();
                raster.get().close();
            }
        });
        RasterAssertions.terminated(raster.get());
    }

    private void click(Cell cell) {
        var g = new BufferedImage(1152, 600, BufferedImage.TYPE_INT_RGB).createGraphics();
        try {
            panel.paint(g);
            for (int id : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
                panel.dispatchEvent(new MouseEvent(panel, id, 0, 0, cell.x() * 36 + 18, cell.y() * 36 + 18,
                        1, false, MouseEvent.BUTTON1));
            }
        } finally {
            g.dispose();
        }
    }
}
