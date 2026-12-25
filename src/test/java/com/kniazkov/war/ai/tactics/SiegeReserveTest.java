package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.Siege;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleLine;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Резерв осады, прикрытие своих замков и уточнение прогноза после безрезультатных атак. */
final class SiegeReserveTest {
    private static final Cell HOME = new Cell(10, 10);
    private static final Cell REAR = new Cell(2, 2);
    private static final Cell FORT = new Cell(16, 10);
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    @Test
    void freesTheDragonOnlyWhenTheArchersCanHoldWithoutIt() {
        var world = position(TYPES.spearman());
        var dragon = world.troops().add(TYPES.dragon(), Side.RED, HOME);
        var guards = dragon.state();
        for (int i = 0; i < 3; i++) {
            guards = guards.troops().add(TYPES.archer(), Side.RED, HOME).state();
        }
        var few = new Defense(front(guards, 4, 0)).reserve();
        assertTrue(few.contains(dragon.id()));
        var enough = guards.troops().add(TYPES.archer(), Side.RED, HOME).state();
        assertTrue(new Defense(front(enough, 3, 0)).reserve().contains(dragon.id()));
        var reserve = new Defense(front(enough, 4, 0)).reserve();
        assertFalse(reserve.contains(dragon.id()));
        assertEquals(4, reserve.size());
    }

    @Test
    void raisesTheProtectionEstimateOnlyAfterRepeatedFailuresAgainstAKnight() {
        var knight = position(TYPES.knight());
        var usual = chance(front(knight, 4, 0));
        assertEquals(usual, chance(front(knight, 3, 2)));
        assertEquals(usual, chance(front(knight, 4, 1)));
        assertTrue(chance(front(knight, 4, 2)).compareTo(usual) < 0);
        assertEquals(chance(front(knight, 9, 5)), chance(front(knight, 12, 8)));
        var cavalry = position(TYPES.cavalry());
        assertEquals(chance(front(cavalry, 4, 0)), chance(front(cavalry, 4, 2)));
    }

    private BigDecimal chance(Position position) {
        var attack = BattleLine.own(position.troops(REAR), OptionalInt.empty());
        return BattleEstimate.calculate(List.of(attack), position.target(FORT).defense()).victory();
    }

    private WorldState position(UnitType defender) {
        var builder = new WorldMapBuilder(64);
        for (var cell : List.of(HOME, REAR, FORT)) {
            builder.place(new MapObject(MapObject.Type.CASTLE, cell));
        }
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        var red = CastleState.starting(spec, Side.RED);
        var blue = CastleState.starting(spec, Side.BLUE);
        var world = new WorldState(builder.build(), Map.of(HOME, red, REAR, red, FORT, blue));
        var guarded = world.troops().add(defender, Side.BLUE, FORT).state();
        return guarded.troops().add(TYPES.elephant(), Side.RED, REAR).state();
    }

    private Position front(WorldState world, int round, int repulses) {
        var view = new PositionInspection(world, Side.RED);
        var campaign = new Campaign(Map.of(FORT, new Siege(1, round, repulses)), round, Treasury.EMPTY);
        return new Position(new DistanceAtlas(world.map(), 2), view, campaign);
    }
}
