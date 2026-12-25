package com.kniazkov.war.session;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.graph.PositionGraphPass;
import com.kniazkov.war.ai.pass.PassRequest;
import com.kniazkov.war.ai.strength.ArmyPositionPass;
import com.kniazkov.war.ai.strength.ArmyStrengthReport;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Связывает P08 с настоящими P07 и графом сведений, не раскрывая личных свойств чужих войск. */
final class ArmyPositionTest {
    private static final Cell RED = new Cell(2, 10);
    private static final Cell CYAN = new Cell(10, 10);
    private static final Cell SECOND = new Cell(10, 13);
    private static final Cell YELLOW = new Cell(28, 10);

    @Test
    void sameArmiesAreMoreDangerousAcrossTheOpenedMountainPassButNearbyPairsAreUnchanged() {
        var far = armies(true, false, false);
        var opened = armies(true, true, false);
        var before = report(far.game());
        var after = report(opened.game());
        var red = before.sides().get(Side.RED);
        var yellow = before.sides().get(Side.YELLOW);
        assertEquals(3.0, red.overall().total());
        assertEquals(3.0, yellow.overall().total());
        assertEquals(3.0, red.against().get(Side.CYAN).offensive());
        assertTrue(red.against().get(Side.YELLOW).offensive() > 0);
        assertTrue(red.against().get(Side.YELLOW).offensive() < after.sides().get(Side.RED)
                .against().get(Side.YELLOW).offensive());
        assertTrue(yellow.against().get(Side.RED).offensive() < after.sides().get(Side.YELLOW)
                .against().get(Side.RED).offensive());
        assertEquals(red.against().get(Side.CYAN), after.sides().get(Side.RED).against().get(Side.CYAN));
        assertEquals(before.sides().get(Side.CYAN).against().get(Side.RED),
                after.sides().get(Side.CYAN).against().get(Side.RED));
        var isolated = report(armies(false, false, false).game());
        assertEquals(0.0, isolated.sides().get(Side.YELLOW).overall().offensive());
        assertEquals(3.0, isolated.sides().get(Side.YELLOW).overall().unreachable());
        assertTrue(isolated.sides().get(Side.YELLOW).overall().meanTime().isEmpty());
        assertTrue(isolated.sides().get(Side.RED).overall().offensive()
                > isolated.sides().get(Side.YELLOW).overall().offensive());
    }

    @Test
    void addingAnEquallyNearCastleDoesNotChangeTheFightersContributionById() {
        var first = armies(true, false, false);
        var extra = armies(true, false, true);
        assertEquals(first.red(), extra.red());
        var origin = report(first.game()).sides().get(Side.RED);
        var changed = report(extra.game()).sides().get(Side.RED);
        var id = new FighterRef.Own(first.red());
        var before = origin.against().get(Side.CYAN).contributions().get(id);
        var after = changed.against().get(Side.CYAN).contributions().get(id);
        assertEquals(0, before.time().orElseThrow());
        assertEquals(0, after.time().orElseThrow());
        assertEquals(before.value(), after.value());
        assertEquals(before.fighter().strength(), after.fighter().strength());
        assertEquals(1, before.fighter().targets().size());
        assertEquals(2, after.fighter().targets().size());
        assertEquals(origin.overall().offensive(), changed.overall().offensive());
        assertEquals(origin.overall().total(), changed.overall().total());
        assertEquals(origin.overall().contributions().keySet(), changed.overall().contributions().keySet());
    }

    @Test
    void hiddenMovementBlessingsBonusesAndOrdersDoNotChangeTheObserversReport() {
        var red = Orders.HOME;
        var blue = Orders.ENEMY;
        var temple = new Cell(8, 8);
        var map = Orders.map().place(new MapObject(MapObject.Type.TEMPLE, temple)).build();
        var world = new WorldState(map, Orders.castles());
        var friend = world.troops().add(TYPES.spearman(), Side.RED, new Cell(27, 28));
        var enemy = friend.state().troops().add(TYPES.spearman(), Side.BLUE, new Cell(5, 4));
        var hero = enemy.state().troops().add(TYPES.knight(), Side.BLUE, new Cell(5, 3));
        var base = Orders.start(hero.state().withTempleVisited(friend.id(), temple));
        var changed = base.world().withTempleVisited(enemy.id(), temple)
                .withBonuses(hero.id(), List.of(Bonus.FLIGHT, Bonus.MOVEMENT))
                .withRemainingMovement(enemy.id(), 0).withRemainingMovement(hero.id(), 0)
                .troops().assign(Side.BLUE, java.util.Set.of(hero.id()), List.of(new Cell(6, 3)));
        var modified = base.pickups().afterEvent(Side.RED, changed, List.of());
        var firstGraph = graph(base);
        var secondGraph = graph(modified);
        assertEquals(firstGraph.facts(), secondGraph.facts());
        var first = report(base);
        assertEquals(first, report(modified));
        assertEquals(4.0, first.sides().get(Side.RED).overall().total());
        assertEquals(TYPES.spearman().strength() + TYPES.knight().strength(),
                first.sides().get(Side.BLUE).overall().total());
        var visible = first.sides().get(Side.BLUE).overall().contributions();
        assertEquals(2, visible.size());
        visible.keySet().forEach(ref -> assertInstanceOf(FighterRef.Visible.class, ref));
        assertFalse(visible.containsKey(new FighterRef.Own(enemy.id())));
        assertEquals(red, first.sides().get(Side.BLUE).overall().contributions().values().stream()
                .filter(item -> item.nearest().isPresent()).findFirst().orElseThrow().nearest().orElseThrow().castle());
        assertEquals(blue, first.sides().get(Side.RED).overall().contributions().values().iterator().next()
                .nearest().orElseThrow().castle());
    }

    private static ArmyStrengthReport report(GameState game) {
        var graph = graph(game);
        var request = new PassRequest<>(graph.key(), graph);
        var before = game.snapshot();
        var report = request.run(ArmyPositionPass.INSTANCE).valueFor(graph.key()).orElseThrow();
        assertEquals(report, request.run(ArmyPositionPass.INSTANCE).valueFor(graph.key()).orElseThrow());
        assertEquals(before, game.snapshot());
        return report;
    }

    private static PositionGraph graph(GameState game) {
        return PositionGraphPass.INSTANCE.analyze(new SessionPosition(game).forPlayer(Side.RED));
    }

    private static Fixture armies(boolean farPass, boolean shortPass, boolean secondCastle) {
        var map = terrain(farPass, shortPass);
        var towns = new HashMap<Cell, CastleState>();
        castle(map, towns, RED, Side.RED);
        castle(map, towns, CYAN, Side.CYAN);
        castle(map, towns, YELLOW, Side.YELLOW);
        if (secondCastle) {
            castle(map, towns, SECOND, Side.CYAN);
        }
        var world = new WorldState(map.build(), Map.copyOf(towns));
        var red = world.troops().add(TYPES.spearman(), Side.RED, new Cell(9, 12));
        var cyan = red.state().troops().add(TYPES.spearman(), Side.CYAN, new Cell(4, 10));
        var yellow = cyan.state().troops().add(TYPES.spearman(), Side.YELLOW, new Cell(27, 12));
        var funded = yellow.state().economy().credit(Side.RED, 2000).economy().credit(Side.CYAN, 2000)
                .economy().credit(Side.YELLOW, 2000);
        return new Fixture(Orders.advance(GameState.start(funded, Side.RED, 17)), red.id());
    }

    private static WorldMapBuilder terrain(boolean farPass, boolean shortPass) {
        var map = new WorldMapBuilder(64);
        for (int x = 0; x < 64; x++) {
            for (int y = 0; y < 64; y++) {
                map.terrain(new Cell(x, y), Terrain.MOUNTAINS);
            }
        }
        for (int x = 1; x <= 35; x++) {
            if (x != 18) {
                for (int y = 10; y <= 15; y++) {
                    map.terrain(new Cell(x, y), Terrain.PLAIN);
                }
            }
        }
        for (int y = 15; y <= 28; y++) {
            map.terrain(new Cell(17, y), Terrain.PLAIN).terrain(new Cell(19, y), Terrain.PLAIN);
        }
        if (farPass) {
            map.terrain(new Cell(18, 28), Terrain.PLAIN);
        }
        if (shortPass) {
            map.terrain(new Cell(18, 12), Terrain.PLAIN);
        }
        return map;
    }

    private static void castle(WorldMapBuilder map, Map<Cell, CastleState> towns, Cell cell, Side side) {
        map.place(new MapObject(MapObject.Type.CASTLE, cell));
        towns.put(cell, CastleState.starting(new CastleSpec(35, List.of(TYPES.spearman())), side));
    }

    private record Fixture(GameState game, UnitId red) {
    }
}
