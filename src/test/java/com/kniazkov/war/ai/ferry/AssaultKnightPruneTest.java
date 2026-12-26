package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сравнивает старый маршрут P07 со сроком без лишнего поиска пути одного рыцаря. */
final class AssaultKnightPruneTest {
    private static final Cell HOME = new Cell(3, 3);
    private static final Cell START = new Cell(5, 10);
    private static final Cell NEAR = new Cell(16, 10);
    private static final Cell FAR = new Cell(25, 10);
    private static final Cell WATER = new Cell(36, 20);
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    @Test
    void noCarrierKeepsOriginalPathAndExactIndividualPointsWithMovementBonus() {
        var knight = world().troops().add(TYPES.knight(), Side.RED, START);
        var selected = Set.of(knight.id());
        boolean witness = false;
        for (var bonuses : List.<List<Bonus>>of(List.of(), List.of(Bonus.MOVEMENT))) {
            var game = start(knight.state().withBonuses(knight.id(), bonuses).withRemainingMovement(knight.id(), 1));
            assertTrue(AssaultKnight.onlySelf(new FleetBoard(game.forPlayer(Side.RED).inspection()), selected));
            for (var moment : AssaultQuery.Moment.values()) {
                var result = compare(game, selected, moment, Set.of(), Set.of(NEAR, FAR));
                for (var target : List.of(NEAR, FAR)) {
                    var plan = original(game, selected, target, moment, Set.of());
                    var direct = plan.direct().map(value -> OptionalInt.of(value.round()))
                            .orElseGet(OptionalInt::empty);
                    assertEquals(direct, result.get(target));
                    witness |= plan.knight().isPresent();
                }
                assertTrue(result.get(FAR).isEmpty());
            }
        }
        // Старый P07 по-прежнему возвращает отдельный маршрут P05/P06, если он был найден.
        assertTrue(witness);
    }

    @Test
    void selfFlightAndEnemyFlyerDoNotCreateAnAvailableCarrier() {
        var knight = world().troops().add(TYPES.knight(), Side.RED, START);
        var enemy = knight.state().troops().add(TYPES.griffin(), Side.BLUE, NEAR);
        var selected = Set.of(knight.id());
        var game = start(enemy.state().withBonuses(knight.id(), List.of(Bonus.FLIGHT))
                .withRemainingMovement(knight.id(), 2));
        var board = new FleetBoard(game.forPlayer(Side.RED).inspection());
        assertTrue(AssaultKnight.onlySelf(board, selected));
        for (var moment : AssaultQuery.Moment.values()) {
            var result = compare(game, selected, moment, Set.of(), Set.of(NEAR));
            assertTrue(result.get(NEAR).isPresent());
        }
    }

    @Test
    void anyOwnCarrierEvenExcludedOrDistantPreventsPruningAndMixedGroupIsUnchanged() {
        var knight = world().troops().add(TYPES.knight(), Side.RED, START);
        var flyer = knight.state().troops().add(TYPES.griffin(), Side.RED, START);
        var selected = Set.of(knight.id());
        var game = start(flyer.state());
        var view = game.forPlayer(Side.RED).inspection();
        assertFalse(AssaultKnight.onlySelf(new FleetBoard(view), selected));
        compare(game, selected, AssaultQuery.Moment.FULL_TURN, Set.of(), Set.of(NEAR, FAR));
        compare(game, selected, AssaultQuery.Moment.CURRENT, Set.of(flyer.id()), Set.of(NEAR));
        var group = Set.of(knight.id(), flyer.id());
        assertFalse(AssaultKnight.onlySelf(new FleetBoard(view), group));
        compare(game, group, AssaultQuery.Moment.CURRENT, Set.of(), Set.of(NEAR));

        var ship = knight.state().troops().add(TYPES.ship(), Side.RED, WATER);
        var atSea = start(ship.state());
        assertFalse(AssaultKnight.onlySelf(new FleetBoard(atSea.forPlayer(Side.RED).inspection()), selected));
        compare(atSea, selected, AssaultQuery.Moment.CURRENT, Set.of(ship.id()), Set.of(NEAR));
    }

    private static Map<Cell, OptionalInt> compare(SessionPosition game, Set<UnitId> selected,
                                                  AssaultQuery.Moment moment, Set<UnitId> excluded, Set<Cell> targets) {
        var view = game.forPlayer(Side.RED).inspection();
        var query = new AssaultTimesQuery(view, START, selected, targets, moment, excluded);
        var actual = AssaultPass.INSTANCE.times(query);
        for (var target : targets) {
            assertEquals(original(game, selected, target, moment, excluded).time(), actual.get(target));
        }
        return actual;
    }

    private static AssaultPlans original(SessionPosition game, Set<UnitId> selected, Cell target,
                                         AssaultQuery.Moment moment, Set<UnitId> excluded) {
        return AssaultPass.INSTANCE.analyze(new AssaultQuery(game.forPlayer(Side.RED).inspection(),
                START, selected, target, moment, excluded));
    }

    private static SessionPosition start(WorldState world) {
        return new SessionPosition(GameState.start(world, Side.RED, 19));
    }

    private static Terrain terrain(Cell cell) {
        if (cell.y() == START.y() && cell.x() >= START.x() && cell.x() < NEAR.x()) {
            return cell.x() % 3 == 0 ? Terrain.FOREST : Terrain.PLAIN;
        }
        return Terrain.MOUNTAINS;
    }

    private static WorldState world() {
        var map = new WorldMapBuilder(64);
        for (int x = 0; x < 64; x++) {
            for (int y = 0; y < 64; y++) {
                var cell = new Cell(x, y);
                map.terrain(cell, terrain(cell));
            }
        }
        map.terrain(WATER, Terrain.WATER);
        for (var origin : List.of(HOME, NEAR, FAR)) {
            for (int x = 0; x < 2; x++) {
                for (int y = 0; y < 2; y++) {
                    map.terrain(new Cell(origin.x() + x, origin.y() + y), Terrain.PLAIN);
                }
            }
            map.place(new MapObject(MapObject.Type.CASTLE, origin));
        }
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        return new WorldState(map.build(), Map.of(HOME, CastleState.starting(spec, Side.RED),
                NEAR, CastleState.starting(spec, Side.BLUE), FAR, CastleState.starting(spec, Side.CYAN)));
    }
}
