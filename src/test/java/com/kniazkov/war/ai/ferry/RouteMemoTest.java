package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет точный ключ, полный вес, конкурентные промахи и отмену локального кеша P07. */
final class RouteMemoTest {
    private static final Cell START = new Cell(1, 1);
    private static final Cell TARGET = new Cell(5, 5);
    private static final Unit KNIGHT = new Unit(new UnitId(1), UnitCatalog.V1.knight(), Side.RED);
    private static final Unit FLYER = new Unit(new UnitId(2), UnitCatalog.V1.pegasus(), Side.RED);

    @Test
    void exactIdentityIncludesLocationOrderOtherUnitsAndAllPersonalValues() {
        var original = key(List.of(KNIGHT, FLYER));
        assertEquals(original, key(List.of(KNIGHT, FLYER)));
        assertNotEquals(original, key(List.of(FLYER, KNIGHT)));
        assertNotEquals(original, key(List.of(KNIGHT.withRemainingMovement(1), FLYER)));
        assertNotEquals(original, key(List.of(KNIGHT.withBonuses(List.of(Bonus.FLIGHT)), FLYER)));
        assertNotEquals(original, key(List.of(KNIGHT.withTempleVisited(TARGET), FLYER)));
        assertNotEquals(original, key(List.of(KNIGHT)));
        assertNotEquals(original, new RouteMemo.Key(Map.of(TARGET, List.of(KNIGHT, FLYER)),
                original.ids(), TARGET));
        assertNotEquals(original, new RouteMemo.Key(original.own(), Set.of(FLYER.id()), TARGET));
        assertNotEquals(original, new RouteMemo.Key(original.own(), original.ids(), START));
    }

    @Test
    void exactNegativeResultsAreReusableAndDiscardPreventsRepublishing() {
        var memo = new RouteMemo();
        var result = RouteForecast.unreachable();
        assertSame(result, memo.calculate(key(List.of(KNIGHT)), () -> result));
        assertSame(result, memo.calculate(key(List.of(KNIGHT)), RouteMemoTest::unexpected));
        memo.discard();
        assertEquals(0, memo.size());
        assertEquals(0, memo.weight());
        memo.calculate(key(List.of(KNIGHT)), RouteForecast::unreachable);
        assertEquals(0, memo.size());
    }

    @Test
    void accessOrderEvictsOldestByCountAndOversizedWitnessIsNotRetained() {
        var memo = new RouteMemo(2, 64 * 1024);
        var first = key(List.of(KNIGHT));
        var second = key(List.of(KNIGHT, FLYER));
        var third = key(List.of(FLYER, KNIGHT));
        memo.calculate(first, RouteForecast::unreachable);
        memo.calculate(second, RouteForecast::unreachable);
        memo.calculate(first, RouteMemoTest::unexpected);
        memo.calculate(third, RouteForecast::unreachable);
        memo.calculate(first, RouteMemoTest::unexpected);
        var count = new AtomicInteger();
        memo.calculate(second, () -> {
            count.incrementAndGet();
            return RouteForecast.unreachable();
        });
        assertEquals(1, count.get());
        assertEquals(2, memo.size());
        oversized(first);
    }

    private static void oversized(RouteMemo.Key first) {
        var large = new RouteForecast(RouteForecast.Status.REACHED,
                java.util.Collections.nCopies(1000, TARGET), List.of(), List.of(), Optional.empty(), Optional.empty());
        var result = RouteForecast.unreachable();
        var weight = RouteMemoWeight.of(first, result);
        var memo = new RouteMemo(256, weight);
        memo.calculate(first, () -> result);
        assertSame(large, memo.calculate(key(List.of(FLYER, KNIGHT)), () -> large));
        assertEquals(1, memo.size());
        assertEquals(weight, memo.weight());
        assertSame(result, memo.calculate(first, RouteMemoTest::unexpected));
    }

    @Test
    void weightedLimitCountsFullWitnessAndEvictsEvenBeforeEntryLimit() {
        var key = key(List.of(KNIGHT, FLYER));
        var balances = Map.of(KNIGHT.id(), 3, FLYER.id(), 7);
        var visit = new RouteForecast.Visit(START, 1, balances);
        var result = new RouteForecast(RouteForecast.Status.REACHED, List.of(TARGET), List.of(visit), List.of(visit),
                Optional.of(visit),
                Optional.of(new RouteForecast.LastStep(TARGET, RouteForecast.Action.ENTER, balances)));
        long weight = RouteMemoWeight.of(key, result);
        var memo = new RouteMemo(256, weight);
        memo.calculate(key, () -> result);
        assertSame(result, memo.calculate(key, RouteMemoTest::unexpected));
        assertThrows(UnsupportedOperationException.class, () -> result.stops().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.arrival().orElseThrow().remaining().clear());
        memo.calculate(key(List.of(FLYER, KNIGHT)), () -> result);
        assertEquals(1, memo.size());
        assertEquals(weight, memo.weight());
        assertTrue(weight > RouteMemoWeight.of(key, RouteForecast.unreachable()));
    }

    @Test
    void cancellationsBeforeHitAndAfterMissAndExceptionsNeverPublish() {
        var memo = new RouteMemo();
        var first = key(List.of(KNIGHT));
        var second = key(List.of(KNIGHT, FLYER));
        memo.calculate(first, RouteForecast::unreachable);
        try {
            Thread.currentThread().interrupt();
            assertThrows(CancellationException.class, () -> memo.calculate(first, RouteMemoTest::unexpected));
            assertThrows(CancellationException.class, () -> memo.calculate(second, RouteMemoTest::unexpected));
        } finally {
            Thread.interrupted();
        }
        try {
            assertThrows(CancellationException.class, () -> memo.calculate(second, () -> {
                Thread.currentThread().interrupt();
                return RouteForecast.unreachable();
            }));
        } finally {
            Thread.interrupted();
        }
        assertThrows(IllegalStateException.class, () -> memo.calculate(second, () -> {
            throw new IllegalStateException("Проверка сбоя");
        }));
        assertEquals(1, memo.size());
    }

    @Test
    void concurrentMissesDoNotWaitForAnotherSearchAndRetainOneEntry() throws Exception {
        var memo = new RouteMemo();
        var key = key(List.of(KNIGHT));
        var entered = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> memo.calculate(key, () -> search(entered, release)));
            var second = pool.submit(() -> memo.calculate(key, () -> search(entered, release)));
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
            } finally {
                release.countDown();
            }
            assertEquals(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS));
        }
        assertEquals(1, memo.size());
        assertEquals(RouteMemoWeight.of(key, RouteForecast.unreachable()), memo.weight());
        memo.calculate(key, RouteMemoTest::unexpected);
    }

    private static RouteForecast search(CountDownLatch entered, CountDownLatch release) {
        entered.countDown();
        try {
            assertTrue(release.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            var failure = new CancellationException("Ожидание прервано");
            failure.initCause(stopped);
            throw failure;
        }
        return RouteForecast.unreachable();
    }

    private static RouteMemo.Key key(List<Unit> units) {
        return new RouteMemo.Key(Map.of(START, units), Set.of(KNIGHT.id()), TARGET);
    }

    private static RouteForecast unexpected() {
        throw new AssertionError("Повторный расчёт");
    }
}
