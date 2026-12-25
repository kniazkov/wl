package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверка совместимости планов отдельно от расчёта выгоды каждого штурма. */
final class CommitmentTest {
    private static final Cell WEST = new Cell(12, 12);
    private static final Cell EAST = new Cell(20, 12);
    private static final Cell LEFT = new Cell(11, 12);
    private static final Cell RIGHT = new Cell(18, 12);
    private static final Cell CENTER = new Cell(15, 12);
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    @Test
    void cannotAttackTheSecondCastleWithTheSecondWaveOfTheFirstAssault() {
        var position = position(world());
        var left = company(position, LEFT);
        var right = company(position, RIGHT);
        var center = company(position, CENTER);
        var waves = new Proposal(left, WEST, 12, 1, 2, List.of(left, center));
        var east = new Proposal(center, EAST, 10, 1, 10);
        var alone = new Proposal(right, EAST, 5, 1, 4);
        var other = new Proposal(left, WEST, 9, 1, 2);
        // Два отдельных штурма дают 9 + 10. Две волны оставляют востоку только отряд с оценкой 5.
        var choice = new Fronts(position, new Defense(position)).choose(List.of(waves, east, alone, other));
        assertEquals(center.ids(), choice.orElseThrow().members());
        assertEquals(Optional.of(EAST), choice.orElseThrow().destination());
    }

    @Test
    void overlappingFlyingWingAndWholeCompanyCannotReceiveTwoTasks() {
        var position = position(world());
        var left = company(position, LEFT);
        var center = company(position, CENTER);
        var flyers = center.units().stream().filter(unit -> unit.type().canFly()).toList();
        var wing = Company.of(CENTER, flyers, Optional.empty());
        var west = new Proposal(center, WEST, 10, 1, 4);
        var east = new Proposal(wing, EAST, 9, 1, 10);
        var local = new Proposal(left, WEST, 7, 1, 2);
        var choice = new Fronts(position, new Defense(position)).choose(List.of(west, east, local));
        assertEquals(wing.ids(), choice.orElseThrow().members());
    }

    @Test
    void keepsTheFirstOrderWhenOnlyOneTargetIsInPlay() {
        var blue = world().troops().add(TYPES.cavalry(), Side.BLUE, new Cell(20, 17));
        var position = position(blue.state());
        var left = company(position, LEFT);
        var center = company(position, CENTER);
        var wing = Company.of(CENTER, center.units().stream().filter(unit -> unit.type().canFly()).toList(),
                Optional.empty());
        var quick = new Proposal(wing, EAST, 12, 1, 21);
        var entire = new Proposal(center, EAST, 11, 1, 22);
        var defense = new Defense(position);
        assertEquals(1, defense.reserves(EAST).size());
        var ignored = new Proposal(left, WEST, 0, 0, 2);
        var choice = new Fronts(position, defense).choose(List.of(quick, entire, ignored));
        assertEquals(wing.ids(), choice.orElseThrow().members());
    }

    @Test
    void aReserveForNextTurnDoesNotDivertADistantMarch() {
        var blue = world().troops().add(TYPES.dragon(), Side.BLUE, new Cell(20, 17));
        var position = position(blue.state());
        var column = company(position, LEFT);
        var far = new Proposal(column, EAST, 12, 1, column.points() + column.pace() + 1);
        var near = new Proposal(column, WEST, 10, 1, 2);
        var choice = new Fronts(position, new Defense(position)).choose(List.of(near, far));
        assertEquals(Optional.of(EAST), choice.orElseThrow().destination());
    }

    @Test
    void onlyTheFastDetachmentCanReachBothCastles() {
        var origin = new Cell(16, 20);
        var slow = world().troops().add(TYPES.heavyInfantry(), Side.BLUE, origin);
        var fast = slow.state().troops().add(TYPES.cavalry(), Side.BLUE, origin);
        var defense = new Defense(position(fast.state()));
        var expected = List.of(new Threats.Support(origin, List.of(TYPES.cavalry())));
        assertEquals(expected, defense.reserves(EAST));
        assertEquals(expected, defense.reserves(WEST));
    }

    @Test
    void aThirdSideCannotReinforceTheEnemy() {
        var another = world().troops().add(TYPES.cavalry(), Side.YELLOW, new Cell(16, 17));
        var defense = new Defense(position(another.state()));
        assertTrue(defense.reserves(EAST).isEmpty());
        assertTrue(defense.reserves(WEST).isEmpty());
    }

    private Company company(Position position, Cell origin) {
        return Company.of(origin, position.troops(origin), Optional.empty());
    }

    private Position position(WorldState world) {
        return new Position(new DistanceAtlas(world.map(), 2), new PositionInspection(world, Side.RED));
    }

    private WorldState world() {
        var builder = new WorldMapBuilder(64);
        var home = new Cell(2, 2);
        for (var site : List.of(home, WEST, EAST)) {
            builder.place(new MapObject(MapObject.Type.CASTLE, site));
        }
        var map = builder.build();
        var spec = new CastleSpec(35, List.of(TYPES.cavalry()));
        var castles = Map.of(home, CastleState.starting(spec, Side.RED),
                WEST, CastleState.starting(spec, Side.BLUE), EAST, CastleState.starting(spec, Side.BLUE));
        var world = new WorldState(map, castles);
        for (var site : List.of(LEFT, RIGHT, CENTER)) {
            world = world.troops().add(TYPES.cavalry(), Side.RED, site).state();
        }
        return world.troops().add(TYPES.griffin(), Side.RED, CENTER).state();
    }
}
