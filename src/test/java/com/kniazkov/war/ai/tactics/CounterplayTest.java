package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Два замка делят один резерв. Альтернативный отряд может менять лучший ответ. */
final class CounterplayTest {
    private static final Cell SHARED = new Cell(15, 20);
    private static final Cell WEST = new Cell(10, 20);
    private static final Cell EAST = new Cell(20, 20);

    @Test
    void oneReserveCanOnlySaveOneCastle() {
        var west = new Counterplay(Map.of(SHARED, 8.0));
        var east = new Counterplay(Map.of(SHARED, 6.0));
        assertEquals(8, west.together(east));
        assertEquals(8, east.together(west));
        assertEquals(6, Counterplay.NONE.together(east));
    }

    @Test
    void findsTheBestPairEvenWhenTheFirstAssignmentMustChange() {
        var west = new Counterplay(Map.of(SHARED, 10.0, WEST, 8.0));
        var east = new Counterplay(Map.of(SHARED, 9.0, EAST, 3.0));
        // Отправить общий резерв к западу даст только 10 + 3 вместо 8 + 9.
        assertEquals(17, west.together(east));
        assertEquals(17, east.together(west));
    }

    @Test
    void twoIndependentReservesCanBothArrive() {
        var west = new Counterplay(Map.of(WEST, 10.0, SHARED, 8.0));
        var east = new Counterplay(Map.of(EAST, 9.0, SHARED, 3.0));
        assertEquals(19, west.together(east));
    }
}
