package com.kniazkov.war.session;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.movement.Board;
import com.kniazkov.war.engine.movement.Detachment;
import com.kniazkov.war.engine.movement.Itinerary;
import com.kniazkov.war.engine.state.WorldState;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.FIELD;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** После боя проверяется ближайшее действие всего оставшегося отряда. */
final class AfterBattleTest {
    private static final Cell NEXT = new Cell(11, 10);

    @Test
    void onePointIsEnoughOnlyWithARoad() {
        var road = new WorldState(Orders.map().road(NEXT).build(), Orders.castles());
        var foot = road.troops().add(TYPES.spearman(), Side.RED, FIELD);
        assertTrue(available(foot.state().withRemainingMovement(foot.id(), 1), foot.id()));
        var other = Orders.world().troops().add(TYPES.spearman(), Side.RED, FIELD);
        assertFalse(available(other.state().withRemainingMovement(other.id(), 1), other.id()));
    }

    @Test
    void affordableAttackInAnOtherwiseInaccessibleForestKeepsFocus() {
        var builder = Orders.map();
        for (var cell : new Board(Orders.world()).neighbors(FIELD)) {
            builder.terrain(cell, Terrain.FOREST);
        }
        var foot = new WorldState(builder.build(), Orders.castles()).troops().add(TYPES.spearman(), Side.RED, FIELD);
        var tired = foot.state().withRemainingMovement(foot.id(), 2);
        assertFalse(available(tired, foot.id()));
        var enemy = tired.troops().add(TYPES.orc(), Side.BLUE, NEXT);
        assertTrue(available(enemy.state(), foot.id()));
        assertFalse(available(enemy.state().withRemainingMovement(foot.id(), 1), foot.id()));
    }

    @Test
    void noAutomaticSelectionOfOnlyTheFastest() {
        var slow = Orders.world().troops().add(TYPES.spearman(), Side.RED, FIELD);
        var fast = slow.state().troops().add(TYPES.archer(), Side.RED, FIELD);
        var tired = fast.state().withRemainingMovement(slow.id(), 0);
        assertTrue(available(tired, fast.id()));
        assertFalse(available(tired, slow.id(), fast.id()));
    }

    @Test
    void shipCanSailWithExhaustedPassengerButCannotAttack() {
        var map = Orders.map().terrain(FIELD, Terrain.WATER).terrain(NEXT, Terrain.WATER).build();
        var ship = new WorldState(map, Orders.castles()).troops().add(TYPES.ship(), Side.RED, FIELD);
        var rider = ship.state().troops().add(TYPES.cavalry(), Side.RED, FIELD);
        var tired = rider.state().withRemainingMovement(rider.id(), 0);
        assertTrue(available(tired, ship.id(), rider.id()));
        var enemy = tired.troops().add(TYPES.ship(), Side.BLUE, NEXT);
        assertFalse(available(enemy.state(), ship.id(), rider.id()));
        assertTrue(available(enemy.state().withRemainingMovement(rider.id(), 2), ship.id(), rider.id()));
    }

    private boolean available(WorldState world, UnitId... ids) {
        var group = Detachment.select(world, Side.RED, Set.of(ids)).orElseThrow();
        return new Itinerary(group).canAct();
    }
}
