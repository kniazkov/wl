package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.Shoreline;
import com.kniazkov.war.ui.map.vector.water.WaterTopology;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Приёмка единой области канала, без изменения клеточной игровой географии. */
final class RiverGeometryTest {
    private static final int TILE = RasterScale.CELL_PIXELS;

    @Test
    void realMapCentersCardinalPassagesDryCornersAndWidths() {
        var map = RiverCases.mixed().build();
        var river = RiverCases.geometry(map);
        verify(river, map, 64, 64);
        // Двухклеточный поперечник непрерывно покрывает два исходных центра.
        for (int x = 30 * TILE + 18; x <= 31 * TILE + 18; x++) {
            assertTrue(river.sample(x, 12 * TILE + 18).wet());
        }
        // Сухой перешеек у соседних поворотов и диагональный контакт не затоплены.
        assertFalse(river.sample(16 * TILE + 18, 16 * TILE + 18).wet());
        assertFalse(river.sample(41 * TILE, 41 * TILE).wet());
        assertFalse(river.sample(42 * TILE, 42 * TILE).wet());
        assertTrue(river.sample(30 * TILE + 18, 15 * TILE + 18).wet());
    }

    @Test
    void threePinnedScenesHaveAllCentersAndRealMouthsWithoutNewWater() {
        for (int mode = 0; mode < 3; mode++) {
            var map = RiverCases.reference(mode);
            var river = RiverCases.geometry(map);
            verify(river, map, 16, 10);
            var shore = new Shoreline(new WaterTopology(river.topology().geography()))
                    .sample(new ShorePlan(0, 0, 16 * TILE + 1, 10 * TILE + 1));
            for (int y = 0; y < 10; y++) {
                for (int x = 0; x < 16; x++) {
                    var cell = new Cell(x, y);
                    for (var direction : river.topology().mouths(cell)) {
                        int px = x * TILE + 18 + direction.dx() * 18;
                        int py = y * TILE + 18 + direction.dy() * 18;
                        for (int step = -6; step <= 6; step++) {
                            int u = px + direction.dx() * step;
                            int v = py + direction.dy() * step;
                            assertTrue(river.sample(u, v).wet(), "Разрыв русла в устье");
                            assertTrue(shore.distance(u, v) > 0, "Нет общей части с открытой водой");
                        }
                    }
                }
            }
        }
    }

    @Test
    void neighboringMouthsMakeOneWideExitRatherThanTwoForks() {
        for (int mode : new int[]{0, 2}) {
            var river = RiverCases.geometry(RiverCases.reference(mode));
            int left = (mode == 0 ? 11 : 5) * TILE + 18;
            int edge = 8 * TILE;
            for (int x = left; x <= left + TILE; x++) {
                for (int y = edge - 6; y <= edge + 6; y++) {
                    assertTrue(river.sample(x, y).wet(), "Раздвоение широкого устья");
                }
            }
        }
    }

    @Test
    void globalCoordinatesAndTangentAreExactAcrossBlockSeamsAndReconstruction() {
        var map = RiverCases.mixed().build();
        var a = RiverCases.geometry(map);
        var b = RiverCases.geometry(map);
        // Настоящий стык 16/16, на повороте и слиянии. Один проход и
        // четыре обратных региональных обхода сравнивают полный результат.
        int left = 14 * TILE;
        int top = 14 * TILE;
        int side = 4 * TILE;
        var field = new RiverSample[side * side];
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                field[y * side + x] = a.sample(left + x + .375, top + y + .625);
            }
        }
        for (int part = 3; part >= 0; part--) {
            int half = side / 2;
            for (int y = part / 2 * half; y < (part / 2 + 1) * half; y++) {
                for (int x = part % 2 * half; x < (part % 2 + 1) * half; x++) {
                    var value = b.sample(left + x + .375, top + y + .625);
                    assertEquals(field[y * side + x], value);
                    assertEquals(1, Math.hypot(value.tangentX(), value.tangentY()), 1e-12);
                }
            }
        }
    }

    @Test
    void longRiverAndConfluenceAtActualSixteenCellBoundaryStayConnected() {
        var builder = new WorldMapBuilder(64);
        for (int x = 1; x < 63; x++) {
            builder.terrain(new Cell(x, 16), Terrain.RIVER);
        }
        for (int y = 4; y < 16; y++) {
            builder.terrain(new Cell(16, y), Terrain.RIVER);
        }
        var map = builder.build();
        var river = RiverCases.geometry(map);
        for (int x = TILE + 18; x <= 62 * TILE + 18; x++) {
            assertTrue(river.sample(x, 16 * TILE + 18).wet());
        }
        for (int y = 4 * TILE + 18; y <= 16 * TILE + 18; y++) {
            assertTrue(river.sample(16 * TILE + 18, y).wet());
        }
        assertEquals(3, river.topology().connections(new Cell(16, 16)).size());
        // Стык четырёх реальных блоков на двух осях; не соединяем углом
        // сухую клетку к северо-западу от тройного узла.
        assertFalse(river.sample(16 * TILE, 16 * TILE).wet());
        assertFalse(river.sample(15 * TILE + 18, 15 * TILE + 18).wet());
    }

    @Test
    void bridgesDoNotChangeChannelAndPureWaterStraitDoesNotBecomeRiver() {
        var map = RiverCases.mixed().build();
        var copy = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                var cell = new Cell(x, y);
                copy.terrain(cell, map.terrain(cell));
            }
        }
        var with = RiverCases.geometry(map);
        var without = RiverCases.geometry(copy.build());
        for (int y = 9 * TILE; y < 17 * TILE; y += 3) {
            for (int x = 29 * TILE; x < 33 * TILE; x += 3) {
                assertEquals(with.sample(x, y), without.sample(x, y));
            }
        }
        var b = new WorldMapBuilder(64);
        for (int y = 5; y <= 20; y++) {
            b.terrain(new Cell(12, y), Terrain.WATER);
        }
        b.terrain(new Cell(11, 4), Terrain.RIVER);
        var strait = RiverCases.geometry(b.build());
        assertTrue(strait.topology().mouths(new Cell(11, 4)).isEmpty());
        for (int y = 5 * TILE; y <= 20 * TILE; y++) {
            assertFalse(strait.sample(12 * TILE + 18, y).wet());
        }
    }

    private static void verify(RiverGeometry river, WorldMap map, int width, int height) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                var cell = new Cell(x, y);
                if (map.terrain(cell) == Terrain.RIVER) {
                    assertTrue(river.sample(x * TILE + 18, y * TILE + 18).wet(), () -> "Сухой центр " + cell);
                    passages(river, cell);
                } else if (map.terrain(cell) != Terrain.WATER) {
                    // Проверяем и окрестности углов, а не только центры суши.
                    for (int dy : new int[]{1, 18, 35}) {
                        for (int dx : new int[]{1, 18, 35}) {
                            assertFalse(river.sample(x * TILE + dx, y * TILE + dy).wet(), () -> "Ложная вода " + cell);
                        }
                    }
                }
            }
        }
    }

    private static void passages(RiverGeometry river, Cell cell) {
        int x = cell.x() * TILE + 18;
        int y = cell.y() * TILE + 18;
        for (var direction : river.topology().connections(cell)) {
            for (int step : new int[]{15, 18, 21}) {
                assertTrue(river.sample(x + direction.dx() * step, y + direction.dy() * step).wet(),
                        () -> "Разрыв около " + cell + " " + direction);
            }
        }
    }
}
