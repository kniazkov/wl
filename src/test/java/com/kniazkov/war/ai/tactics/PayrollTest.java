package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сроки и жалование в примерах с четырьмя грифонами и двумя копейщиками за раунд. */
final class PayrollTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    @Test
    void distributingFourGriffinsBetweenOneTwoOrFourCastlesChangesTheirDeadline() {
        var order = Training.of(new ProductionOrder(TYPES.griffin()), 0);
        assertEquals(26, 6 + order.release(4));
        assertEquals(16, 6 + order.release(2));
        assertEquals(11, 6 + order.release(1));
        assertEquals(0, order.wages(4, 2));
        assertEquals(70, order.wages(10, 2));
        assertEquals(60, order.wages(10, 1));
    }

    @Test
    void knightMayAccelerateTheNextReleaseButCannotChangeAnExistingDeadline() {
        var initial = new ProductionOrder(TYPES.griffin());
        var started = initial.advance(0).advance(0);
        var later = Training.of(started, 1);
        assertEquals(3, later.first());
        assertEquals(7, later.release(2));
        var earlier = Training.of(initial.advance(1), 0);
        assertEquals(3, earlier.first());
        assertEquals(8, earlier.release(2));
        assertEquals(1, Training.of(new ProductionOrder(TYPES.archer()), 3).interval());
    }

    @Test
    void twoSpearmenPerRoundLeaveExactlyZeroAtThirdPaymentAndLackEightAtFourth() {
        var order = Training.of(new ProductionOrder(TYPES.spearman()), 0);
        var payroll = new Payroll(funds(), 4);
        payroll.reserve(order, 4);
        assertFalse(payroll.affords(order, 4));
        assertEquals(2, payroll.after(4));
        payroll.reserve(order, 4);
        assertEquals(10, payroll.after(1));
        assertEquals(6, payroll.after(2));
        assertEquals(0, payroll.after(3));
        assertEquals(-8, payroll.after(4));
        var shorter = new Payroll(funds(), 3);
        shorter.reserve(order, 3);
        assertTrue(shorter.affords(order, 3));
    }

    private PositionInspection funds() {
        var west = new Cell(4, 4);
        var east = new Cell(31, 31);
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, west))
                .place(new MapObject(MapObject.Type.CASTLE, east)).build();
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        var town = CastleState.starting(spec, Side.RED);
        var world = new WorldState(map, Map.of(west, town, east, town));
        for (int i = 0; i < 7; i++) {
            world = world.troops().add(TYPES.elephant(), Side.RED, west).state();
        }
        return new PositionInspection(world.economy().spend(Side.RED, 238), Side.RED);
    }
}
