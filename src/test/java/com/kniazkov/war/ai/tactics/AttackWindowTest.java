package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.Fortification;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.OwnCastleView;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleLine;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сроки и вероятности из примера P27 с кавалеристом и тяжёлой пехотой. */
final class AttackWindowTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell CITY = new Cell(12, 12);
    private static final Cell FIRST = new Cell(16, 15);
    private static final Cell SECOND = new Cell(8, 19);

    @Test
    void distinguishesUnitsProducedBeforeAndAfterTheAttack() {
        var now = strike(Side.BLUE, FIRST, 1);
        var later = strike(Side.RED, SECOND, 1);
        var threats = AttackWindow.possible(Side.YELLOW, List.of(now, later));
        var immediate = threats.getFirst();
        var next = threats.getLast();
        assertEquals(2, threats.size());
        assertEquals(1, immediate.turns());
        assertEquals(1, next.turns());
        assertEquals(0, immediate.releases());
        assertEquals(1, next.releases());
        var guards = garrison();
        assertEquals(0.76, holds(guards, immediate, 4), 1e-10);
        assertEquals(0.76, holds(guards, immediate, 5), 1e-10);
        assertEquals(0.88, holds(guards, immediate, 6), 1e-10);
        assertEquals(0.9712, holds(guards, next, 4), 1e-10);
        assertEquals(0.9904, holds(guards, next, 5), 1e-10);
        assertEquals(0.9952, holds(guards, next, 6), 1e-10);
    }

    @Test
    void neverCombinesDifferentSidesOrTwoDetachmentsOfOneStack() {
        var first = strike(Side.BLUE, FIRST, 1);
        var slower = strike(Side.BLUE, FIRST, 2);
        var late = strike(Side.BLUE, SECOND, 2);
        var other = strike(Side.RED, SECOND, 1);
        var options = AttackWindow.possible(Side.YELLOW, List.of(first, slower, late, other));
        var series = options.stream().filter(item -> item.waves().size() > 1).toList();
        assertEquals(2, series.size());
        for (var pair : series) {
            assertEquals(2, pair.turns());
            assertEquals(1, pair.releases());
            assertTrue(pair.waves().contains(first.attack()));
            assertTrue(pair.waves().contains(late.attack()));
            assertFalse(pair.waves().contains(other.attack()));
            assertFalse(pair.waves().contains(slower.attack()));
        }
    }

    @Test
    void evaluatesThreeDistinctWavesInEveryOrder() {
        var strikes = List.of(strike(Side.RED, FIRST, 1), strike(Side.RED, SECOND, 2),
                strike(Side.RED, new Cell(17, 18), 1));
        var triples = AttackWindow.possible(Side.YELLOW, strikes).stream()
                .filter(item -> item.waves().size() == 3).distinct().toList();
        assertEquals(6, triples.size());
        assertTrue(triples.stream().allMatch(item -> item.turns() == 2 && item.releases() == 2));
    }

    private double holds(Garrison guards, AttackWindow plan, int walls) {
        var defense = guards.at(plan.releases(), walls);
        return 1 - BattleEstimate.calculate(plan.waves(), defense).victory().doubleValue();
    }

    private Threats.Strike strike(Side owner, Cell from, int moves) {
        var cavalry = BattleLine.visible(List.of(TYPES.cavalry()), 0);
        return new Threats.Strike(from, owner, moves, cavalry, 6);
    }

    private Garrison garrison() {
        var order = new ProductionOrder(TYPES.heavyInfantry(), 1, 1);
        var town = new OwnCastleView(CITY, 35, new Fortification(4, 0), List.of(order.type()),
                Optional.of(order), false);
        var unit = new Unit(new UnitId(1), order.type(), Side.YELLOW);
        return new Garrison(Side.YELLOW, town, List.of(unit));
    }
}
