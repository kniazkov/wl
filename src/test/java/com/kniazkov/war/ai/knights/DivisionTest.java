package com.kniazkov.war.ai.knights;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.core.bonus.Bonus.COMMAND_1;
import static com.kniazkov.war.core.bonus.Bonus.COMMAND_2;
import static com.kniazkov.war.core.bonus.Bonus.COMMAND_3;
import static com.kniazkov.war.core.bonus.Bonus.COMMAND_4;
import static com.kniazkov.war.core.bonus.Bonus.DEFENSE_2;
import static com.kniazkov.war.core.bonus.Bonus.DEFENSE_4;
import static com.kniazkov.war.core.bonus.Bonus.DEFENSE_5;
import static com.kniazkov.war.core.bonus.Bonus.INVULNERABILITY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сравнение неделимых вещей по примерам P24. */
final class DivisionTest {
    private static final KnightTask FIELD = new KnightTask(true, false, false, 0);

    @Test
    void splitsFourThreeTwoTwoOneExactlyThreeWays() {
        var knights = List.of(knight(1, COMMAND_4, COMMAND_3, COMMAND_2, COMMAND_2, COMMAND_1), knight(2), knight(3));
        var shares = divide(new Meeting(knights, List.of(), List.of()));
        var ratings = shares.values().stream().map(items -> items.stream().mapToInt(Bonus::command).sum()).toList();
        assertEquals(List.of(4, 4, 4), ratings);
        assertEquals(5, shares.values().stream().mapToInt(List::size).sum());
    }

    @Test
    void protectsEveryoneBeforeBalancingValues() {
        var first = knight(1, INVULNERABILITY, INVULNERABILITY);
        var second = knight(2, DEFENSE_5, DEFENSE_5);
        var shares = divide(new Meeting(List.of(first, second), List.of(), List.of()));
        for (var items : shares.values()) {
            assertEquals(List.of(DEFENSE_5, INVULNERABILITY), items);
        }
    }

    @Test
    void balancesTotalValueAfterCommandAndKeepsIndivisibleItemsInPlace() {
        var even = divide(new Meeting(List.of(knight(1, COMMAND_2, COMMAND_2), knight(2, DEFENSE_2, DEFENSE_2)),
                List.of(), List.of()));
        for (var items : even.values()) {
            assertEquals(List.of(COMMAND_2, DEFENSE_2), items);
        }
        var original = new Meeting(List.of(knight(1, COMMAND_4), knight(2, DEFENSE_4)), List.of(), List.of());
        assertTrue(original.next(divide(original)).isEmpty());
    }

    @Test
    void equalInventoriesNeedNoFurtherTransfersRegardlessOfTheOrderOfCopies() {
        var first = knight(1, DEFENSE_2, COMMAND_2, INVULNERABILITY);
        var second = knight(2, INVULNERABILITY, COMMAND_2, DEFENSE_2);
        var original = new Meeting(List.of(first, second), List.of(), List.of());
        assertTrue(original.next(divide(original)).isEmpty());
    }

    @Test
    void aFullGarrisonSharesEvenALargeBagWithoutDiscardingItems() {
        var knights = new ArrayList<Unit>();
        for (int i = 1; i <= 32; i++) {
            knights.add(knight(i));
        }
        var bag = new ArrayList<>(Collections.nCopies(64, COMMAND_1));
        bag.addAll(Collections.nCopies(8, INVULNERABILITY));
        var start = new Meeting(knights, List.of(), bag);
        var result = divide(start);
        assertEquals(32, result.size());
        for (var items : result.values()) {
            assertEquals(2, Collections.frequency(items, COMMAND_1));
            assertTrue(Collections.frequency(items, INVULNERABILITY) <= 1);
        }
        assertEquals(8, result.values().stream().filter(items -> items.contains(INVULNERABILITY)).count());
        Collections.reverse(bag);
        assertEquals(result, divide(new Meeting(knights, List.of(), bag)));
    }

    private Map<UnitId, List<Bonus>> divide(Meeting meeting) {
        return new Division(meeting, ignored -> FIELD).split();
    }

    private Unit knight(int id, Bonus... items) {
        return new Unit(new UnitId(id), UnitCatalog.V1.knight(), Side.RED).withBonuses(List.of(items));
    }
}
