package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.strength.CachedStrengthAssessment;
import com.kniazkov.war.ai.strength.SideStrengthPass;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Параллельные альтернативы используют тот же P07 по независимым целям и неизменяемой позиции. */
final class AssaultParallelTest {
    private static final Cell HOME = new Cell(2, 3);
    private static final Cell FIRST = new Cell(20, 10);
    private static final Cell SECOND = new Cell(32, 10);
    private static final Cell START = new Cell(5, 10);
    private static final Cell BERTH = new Cell(6, 10);
    private static final Cell FLYER = new Cell(5, 11);
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Set<Cell> TARGETS = Set.of(FIRST, SECOND, new Cell(21, 11), HOME, new Cell(-1, 0));

    @Test
    void flightAndShipAlternativesKeepExactTimesAndAliasForOneTwoThreeWorkers() {
        var fixture = world(64);
        var view = fixture.position().forPlayer(Side.RED).inspection();
        var before = fixture.position().game().snapshot();
        for (int workers : List.of(1, 2, 3)) {
            try (var pool = new AlternativePool(workers)) {
                for (var moment : AssaultQuery.Moment.values()) {
                    compare(fixture, Set.of(fixture.knight()), moment, Set.of(), pool);
                    compare(fixture, Set.of(fixture.knight()), moment, Set.of(fixture.pegasus()), pool);
                    compare(fixture, Set.of(fixture.foot()), moment, Set.of(), pool);
                    compare(fixture, Set.of(fixture.foot()), moment, Set.of(fixture.ship()), pool);
                    compare(fixture, Set.of(fixture.foot(), fixture.knight()), moment, Set.of(), pool);
                }
            }
        }
        assertEquals(before, fixture.position().game().snapshot());
        assertTrue(view.ownUnit(fixture.knight()).isPresent());
    }

    @Test
    void productionCachedAssessmentsOnLargeMapAreExactlyTheSequentialScores() {
        var fixture = world(128);
        var assessment = new CachedStrengthAssessment();
        for (var side : List.of(Side.RED, Side.BLUE, Side.CYAN)) {
            var position = fixture.position().forPlayer(side);
            assertEquals(SideStrengthPass.INSTANCE.analyze(new PositionGraph(position)),
                    assessment.assess(position).orElseThrow());
        }
        assessment.clear();
    }

    private static void compare(Fixture fixture, Set<UnitId> selected, AssaultQuery.Moment moment,
                                Set<UnitId> excluded, AlternativePool pool) {
        var view = fixture.position().forPlayer(Side.RED).inspection();
        var query = new AssaultTimesQuery(view, START, selected, TARGETS, moment, excluded);
        var expected = AssaultPass.INSTANCE.times(query);
        var actual = AssaultPass.INSTANCE.times(query, pool);
        assertEquals(expected, actual);
        assertEquals(actual, AssaultPass.INSTANCE.times(query, pool));
        assertEquals(OptionalInt.empty(), actual.get(HOME));
        assertEquals(actual.get(FIRST), actual.get(new Cell(21, 11)));
        for (var target : TARGETS) {
            assertEquals(AssaultPass.INSTANCE.analyze(new AssaultQuery(view, START, selected, target, moment,
                    excluded)).time(), actual.get(target));
        }
    }

    private static WorldMapBuilder terrain(int size) {
        var map = new WorldMapBuilder(size);
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                map.terrain(new Cell(x, y), y >= 9 && y <= 12 && x <= 34
                        ? Terrain.PLAIN : Terrain.MOUNTAINS);
            }
        }
        for (int x = BERTH.x(); x < SECOND.x(); x++) {
            map.terrain(new Cell(x, BERTH.y()), Terrain.WATER);
        }
        return map;
    }

    private static Fixture world(int size) {
        var map = terrain(size);
        for (var castle : List.of(HOME, FIRST, SECOND)) {
            for (int x = 0; x < 2; x++) {
                for (int y = 0; y < 2; y++) {
                    map.terrain(new Cell(castle.x() + x, castle.y() + y), Terrain.PLAIN);
                }
            }
            map.place(new MapObject(MapObject.Type.CASTLE, castle));
        }
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        var world = new WorldState(map.build(), Map.of(HOME, CastleState.starting(spec, Side.RED),
                FIRST, CastleState.starting(spec, Side.BLUE), SECOND, CastleState.starting(spec, Side.CYAN)));
        var knight = world.troops().add(TYPES.knight(), Side.RED, START);
        var foot = knight.state().troops().add(TYPES.spearman(), Side.RED, START);
        var ship = foot.state().troops().add(TYPES.ship(), Side.RED, BERTH);
        var pegasus = ship.state().troops().add(TYPES.pegasus(), Side.RED, START);
        var griffin = pegasus.state().troops().add(TYPES.griffin(), Side.RED, FLYER);
        var changed = griffin.state().withBonuses(knight.id(), List.of(Bonus.MOVEMENT))
                .withRemainingMovement(knight.id(), 1).withRemainingMovement(foot.id(), 1)
                .troops().assign(Side.RED, Set.of(griffin.id()), List.of(new Cell(4, 11)));
        return new Fixture(new SessionPosition(GameState.start(changed, Side.RED, 19)), knight.id(), foot.id(),
                ship.id(), pegasus.id());
    }

    private record Fixture(SessionPosition position, UnitId knight, UnitId foot, UnitId ship, UnitId pegasus) {
    }
}
