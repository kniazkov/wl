package com.kniazkov.war.core.setup.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.IndexedGeometry;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет точность и однократную безопасную публикацию неизменяемых индексов карты. */
final class MapGeometryTest {
    @Test
    void everyIndexAndCastleAliasMatchesMapOnEverySize() {
        for (int size : List.of(64, 128, 256)) {
            var map = map(size);
            var geometry = map.indexedGeometry().orElseThrow();
            assertEquals(size * size, geometry.count());
            for (int index = 0; index < geometry.count(); index++) {
                var cell = new Cell(index % size, index / size);
                assertEquals(cell, geometry.cell(index));
                assertSame(geometry.cell(index), geometry.cell(index));
                var object = map.objectAt(cell);
                var site = object.map(MapObject::origin).orElse(cell);
                assertEquals(site.y() * size + site.x(), geometry.site(index));
                assertEquals(object.filter(item -> item.type() == MapObject.Type.CASTLE).isPresent(),
                        geometry.castle(index));
            }
            assertSame(geometry, map.indexedGeometry().orElseThrow());
            assertThrows(IndexOutOfBoundsException.class, () -> geometry.cell(-1));
            assertThrows(IndexOutOfBoundsException.class, () -> geometry.site(geometry.count()));
            assertThrows(IndexOutOfBoundsException.class, () -> geometry.castle(geometry.count()));
        }
    }

    @Test
    void simultaneousFirstAccessSharesExactlyOneCompletedIndex() throws Exception {
        var map = map(256);
        var ready = new CountDownLatch(3);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(3)) {
            var first = pool.submit(() -> read(map, ready, start));
            var second = pool.submit(() -> read(map, ready, start));
            var third = pool.submit(() -> read(map, ready, start));
            try {
                assertTrue(ready.await(5, TimeUnit.SECONDS));
            } finally {
                start.countDown();
            }
            var geometry = first.get(5, TimeUnit.SECONDS);
            assertSame(geometry, second.get(5, TimeUnit.SECONDS));
            assertSame(geometry, third.get(5, TimeUnit.SECONDS));
            assertEquals(new Cell(255, 255), geometry.cell(65535));
            assertEquals(254 * 256 + 254, geometry.site(65535));
            assertTrue(geometry.castle(65535));
        }
    }

    @Test
    void interruptedInitializationPublishesNothingAndCanBeRetried() {
        var map = map(64);
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, map::indexedGeometry);
        } finally {
            Thread.interrupted();
        }
        var ready = map.indexedGeometry().orElseThrow();
        assertEquals(new Cell(63, 63), ready.cell(4095));
        assertEquals(62 * 64 + 62, ready.site(4095));
        assertSame(ready, map.indexedGeometry().orElseThrow());
    }

    @Test
    void modifyingBuilderOrCreatingAnotherMapDoesNotReusePreviousGeometry() {
        var builder = new WorldMapBuilder(64);
        var original = builder.build();
        var index = original.indexedGeometry().orElseThrow();
        var castle = new MapObject(MapObject.Type.CASTLE, new Cell(2, 2));
        var updated = builder.place(castle).build();
        var other = updated.indexedGeometry().orElseThrow();
        assertNotSame(index, other);
        assertNotSame(index.cell(0), other.cell(0));
        int alias = 3 * 64 + 3;
        assertEquals(alias, index.site(alias));
        assertEquals(2 * 64 + 2, other.site(alias));
        assertFalse(index.castle(alias));
        assertTrue(other.castle(alias));
        assertSame(index, original.indexedGeometry().orElseThrow());
        assertNotSame(other, builder.build().indexedGeometry().orElseThrow());
    }

    private static IndexedGeometry read(WorldMap map, CountDownLatch ready,
                                        CountDownLatch start) throws InterruptedException {
        ready.countDown();
        assertTrue(start.await(5, TimeUnit.SECONDS));
        return map.indexedGeometry().orElseThrow();
    }

    private static WorldMap map(int size) {
        return new WorldMapBuilder(size)
                .place(new MapObject(MapObject.Type.CASTLE, new Cell(0, 0)))
                .place(new MapObject(MapObject.Type.CASTLE, new Cell(2, 0)))
                .place(new MapObject(MapObject.Type.CASTLE, new Cell(size - 2, size - 2)))
                .place(new MapObject(MapObject.Type.RUINS, new Cell(10, 10)))
                .place(new MapObject(MapObject.Type.TEMPLE, new Cell(11, 11)))
                .place(new MapObject(MapObject.Type.LIBRARY, new Cell(12, 12)))
                .terrain(new Cell(15, 15), Terrain.RIVER).bridge(new Cell(15, 15)).build();
    }
}
