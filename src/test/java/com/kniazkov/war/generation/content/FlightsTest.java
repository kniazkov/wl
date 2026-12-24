package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Один выход из района может обслуживать несколько стартов до проверки боевого баланса. */
final class FlightsTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    @Test
    void sharedNeutralProducerDoesNotForceTheSameTroopsOnEveryStart() {
        var left = draft(0, true, TYPES.archer());
        var right = draft(12, true, TYPES.spearman());
        var exit = draft(6, false, TYPES.griffin());
        var other = draft(10, false, TYPES.orc());
        var flights = new Flights(List.of(left, right, exit, other), new SplittableRandom(32));
        var choices = List.of(other.town().cell(), exit.town().cell());
        var result = flights.assign(Map.of(left.town().cell(), choices, right.town().cell(), choices));
        assertEquals(Map.of(exit.town().cell(), TYPES.griffin()), result);
    }

    @Test
    void aSoleCastleGetsItsOwnWayOutEvenWhenAnotherValleyAlreadyHasFlyers() {
        var sole = draft(0, true, TYPES.catapult());
        var far = draft(20, false, TYPES.griffin());
        var flights = new Flights(List.of(sole, far), new SplittableRandom(1));
        var cell = sole.town().cell();
        assertEquals(Map.of(cell, TYPES.pegasus()), flights.assign(Map.of(cell, List.of())));
    }

    private Draft draft(int x, boolean start, UnitType type) {
        var town = new Town(new Cell(x, 1), start, false, false, new Vicinity(false, false, false));
        return new Draft(town, List.of(type), TYPES.all().subList(0, 12));
    }
}
