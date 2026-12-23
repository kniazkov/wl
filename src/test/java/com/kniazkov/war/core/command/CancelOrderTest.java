package com.kniazkov.war.core.command;

import com.kniazkov.war.core.unit.UnitId;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Проверки состава отряда при отправке команды отмены задания. */
final class CancelOrderTest {
    @Test
    void retainsSelectionAfterPlayerSelectsAnotherUnit() {
        UnitId first = new UnitId(1);
        var selected = new HashSet<>(Set.of(first));
        var command = new CancelOrder(selected);
        selected.clear();
        selected.add(new UnitId(2));
        assertEquals(Set.of(first), command.units());
        assertThrows(UnsupportedOperationException.class, () -> command.units().clear());
    }

    @Test
    void acceptsEightUnitsAndRejectsNine() {
        var selected = LongStream.rangeClosed(1, 8)
                .mapToObj(UnitId::new)
                .collect(Collectors.toCollection(HashSet::new));
        assertEquals(selected, new CancelOrder(selected).units());
        selected.add(new UnitId(9));
        assertThrows(IllegalArgumentException.class, () -> new CancelOrder(selected));
    }

    @Test
    void rejectsEmptyAndIncompleteSelections() {
        assertThrows(IllegalArgumentException.class, () -> new CancelOrder(Set.of()));
        assertThrows(NullPointerException.class, () -> new CancelOrder(null));
        var selected = new HashSet<>(Set.of(new UnitId(1)));
        selected.add(null);
        assertThrows(NullPointerException.class, () -> new CancelOrder(selected));
    }
}
