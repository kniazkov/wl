package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;

/** Входы берутся из утверждённого макета; порядок courses не передаётся алгоритму. */
final class RiverCases {
    // Поставлены готовые клеточные карты всех трёх сцен. Остальные
    // клетки мира не являются продолжением river.html.
    private static final String[][] LAND = {
            {"hmmmmhh.....ff..", "hmmmmmhh..ffff..", "hmmmmmh..fffffff", ".hmmmhhhfffffff.",
                "..hhhhhfffffff..", "...hhhh.fff.ffff", ".ff.hhh..fff.fff", "fff...hh.ff..ff.",
                "ff.....h.~~~~~~~", "......~~~~~~~~~~"},
            {"...ffff.......~~", "..ffff.....ff~~~", ".ffff..fffffff~~", "ff..f..fffffff~~",
                "...ff.ffffff..~~", ".ffff.fffffff.~~", "hfff...ffff...~~", "hhh.ff.fff..f~~~",
                "hh..ffff...ff.~~", "....fff..ffff..~"},
            {"...hhhhhmmmmmhhh", "..hhhhmmmmmmmmhh", "fffhhmmmmmmmmmmm", "ffffhmmmmmmmmmmh",
                ".ffhhmmmmmmmmmhh", "...hhmmmmmhhhff.", "...hhhhmmhh.ffff", "~~..hhhhhh...fff",
                "~~~~~~~~....ff..", "~~~~~~~~~~~....."}
    };
    private static final int[][] COURSES = {
            {1, 1, 2, 1, 3, 1, 3, 2, 4, 2, 5, 2, 5, 3, 5, 4, 5, 5, 6, 5, 7, 5, 7, 4, 8, 4, 8, 3,
                9, 3, 10, 3, 10, 4, 11, 4, 11, 5, 11, 6, 12, 6, 11, 7, 12, 7},
            {1, 7, 2, 7, 2, 6, 3, 6, 3, 5, 3, 4, 4, 4, 5, 4, 5, 5, 6, 5, 6, 6, 7, 6, 8, 6, 8, 5,
                8, 4, 8, 3, 9, 3, 10, 3, 10, 4, 11, 4, 12, 4, 12, 5, 13, 5},
            {12, 1, 11, 1, 11, 2, 10, 2, 9, 2, 9, 3, 9, 4, 8, 4, 7, 4, 6, 4, 6, 5, 5, 5, 5, 6, 6, 6,
                5, 7, 6, 7}
    };

    private RiverCases() {
    }

    static WorldMap reference(int mode) {
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < LAND[mode].length; y++) {
            for (int x = 0; x < 16; x++) {
                builder.terrain(new Cell(x, y), terrain(LAND[mode][y].charAt(x)));
            }
        }
        return river(builder, COURSES[mode]).build();
    }

    static WorldMapBuilder river(WorldMapBuilder builder, int... coords) {
        for (int i = 0; i < coords.length; i += 2) {
            builder.terrain(new Cell(coords[i], coords[i + 1]), Terrain.RIVER);
        }
        return builder;
    }

    static RiverGeometry geometry(WorldMap map) {
        return new RiverGeometry(new RiverTopology(new LandscapeGeometry(map)));
    }

    static WorldMapBuilder mixed() {
        var builder = new WorldMapBuilder(64);
        // Прямая по x, S-изгиб на стыке 16/16, соседний поворот и приток.
        river(builder, 12, 13, 13, 13, 14, 13, 15, 13, 15, 14, 15, 15, 16, 15, 17, 15,
                17, 16, 17, 17, 16, 17, 15, 17, 15, 18, 15, 19, 16, 19, 17, 19, 18, 19,
                19, 19, 19, 18, 19, 17, 20, 17, 21, 17, 19, 16, 19, 15, 19, 14);
        // Двухклеточная вертикальная секция, затем одна, мост 2 и мост 1.
        river(builder, 30, 9, 30, 10, 30, 11, 31, 11, 30, 12, 31, 12, 30, 13, 31, 13,
                30, 14, 30, 15, 30, 16);
        builder.bridge(new Cell(30, 12)).bridge(new Cell(31, 12)).road(new Cell(29, 12))
                .road(new Cell(32, 12)).bridge(new Cell(30, 15)).road(new Cell(29, 15)).road(new Cell(31, 15));
        builder.terrain(new Cell(30, 17), Terrain.WATER).terrain(new Cell(31, 17), Terrain.WATER);
        // Диагональные касания, вообще не имеющие кардинальной связи.
        river(builder, 40, 40, 41, 41, 42, 42);
        return builder;
    }

    private static Terrain terrain(char symbol) {
        return switch (symbol) {
            case '~' -> Terrain.WATER;
            case 'm' -> Terrain.MOUNTAINS;
            case 'h' -> Terrain.HILLS;
            case 'f' -> Terrain.FOREST;
            default -> Terrain.PLAIN;
        };
    }
}
