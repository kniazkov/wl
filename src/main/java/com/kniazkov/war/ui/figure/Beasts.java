package com.kniazkov.war.ui.figure;

import java.awt.Color;

import static com.kniazkov.war.ui.figure.Brush.GOLD;
import static com.kniazkov.war.ui.figure.Brush.INK;
import static com.kniazkov.war.ui.figure.Brush.LEATHER;
import static com.kniazkov.war.ui.figure.Brush.LIGHT;
import static com.kniazkov.war.ui.figure.Brush.OCHRE;
import static com.kniazkov.war.ui.figure.Brush.SLATE;
import static com.kniazkov.war.ui.figure.Brush.STEEL;

/** Звери и крылатые воины. */
final class Beasts {
    private Beasts() {
    }

    static void cavalry(Brush b) {
        b.shape(LEATHER, 15, 79, 10, 52, 18, 54, 14, 33, 22, 38, 29, 17, 52, 13, 69, 28);
        b.line(GOLD, 4, 21, 48, 26, 34, 36, 24);
        horse(b, OCHRE);
        b.shape(b.flag(), 36, 24, 53, 17, 70, 27, 74, 47, 61, 34, 54, 39);
        b.line(GOLD, 3, 43, 24, 54, 22, 65, 28);
    }

    static void pegasus(Brush b) {
        b.shape(STEEL, 21, 55, 24, 32, 34, 18, 58, 18, 64, 34);
        horse(b, LIGHT);
        wing(b);
    }

    private static void horse(Brush b, Color coat) {
        b.shape(coat, 18, 78, 28, 54, 31, 33, 42, 23, 38, 6, 55, 18, 64, 8, 66, 24,
                86, 51, 79, 62, 58, 54, 62, 81, 37, 89);
        b.facet(b.flag(), 34, 35, 44, 27, 37, 56, 29, 67, 25, 67);
        b.shape(b.flag(), 17, 71, 37, 76, 59, 64, 66, 81, 37, 91, 13, 82);
        b.line(GOLD, 3, 23, 77, 37, 81, 59, 70);
        b.line(INK, 5, 58, 40, 61, 39);
        b.line(INK, 3, 77, 52, 79, 53);
        b.line(LEATHER, 4, 67, 56, 76, 42);
        b.line(INK, 3, 68, 55, 44, 57, 48, 36);
        b.disk(GOLD, 45, 54, 5);
    }

    private static void wing(Brush b) {
        b.shape(LIGHT, 37, 79, 13, 69, 23, 65, 7, 51, 18, 52, 5, 25, 32, 39, 43, 56, 45, 72);
        b.facet(STEEL, 17, 39, 32, 51, 41, 71, 31, 61);
        b.line(SLATE, 3, 19, 52, 32, 63);
        b.line(SLATE, 3, 24, 65, 34, 70);
    }

    static void griffin(Brush b) {
        b.shape(b.flag(), 21, 80, 31, 39, 59, 40, 74, 75, 52, 91);
        b.shape(GOLD, 57, 32, 79, 35, 91, 49, 85, 60, 76, 49, 57, 54);
        b.shape(LIGHT, 29, 52, 36, 34, 26, 11, 45, 19, 49, 5, 59, 19, 79, 32, 61, 42, 68, 61,
                59, 58, 55, 73, 42, 60);
        b.shape(GOLD, 46, 26, 68, 33, 55, 39);
        b.line(INK, 4, 56, 32, 56, 34);
        b.line(GOLD, 4, 48, 81, 57, 81, 68, 72);
        wing(b);
    }

    static void wolf(Brush b) {
        b.shape(b.flag(), 13, 78, 18, 50, 78, 50, 83, 78, 48, 91);
        b.shape(SLATE, 6, 6, 35, 23, 48, 19, 61, 23, 90, 6, 80, 41, 89, 58, 73, 55, 76, 68, 48, 77,
                20, 68, 23, 55, 7, 58, 16, 41);
        for (int i = 0; i < 2; i++) {
            b.facet(b.flag(), 12, 14, 30, 26, 20, 34);
            b.facet(STEEL, 12, 53, 23, 45, 40, 55, 35, 67, 27, 63, 31, 53);
            b.mirror();
        }
        b.eyes(GOLD);
        b.shape(LIGHT, 29, 66, 48, 38, 67, 66, 48, 80);
        b.shape(INK, 38, 60, 58, 60, 48, 70);
        b.facet(STEEL, 42, 62, 49, 62, 45, 65);
    }

    static void elephant(Brush b) {
        for (int i = 0; i < 2; i++) {
            b.shape(STEEL, 36, 27, 17, 13, 5, 24, 7, 54, 18, 72, 35, 63);
            b.facet(SLATE, 27, 35, 11, 26, 16, 51, 25, 60);
            b.mirror();
        }
        b.shape(STEEL, 23, 24, 34, 11, 62, 11, 73, 24, 68, 54, 56, 67, 53, 79, 64, 78,
                61, 89, 45, 91, 39, 66, 28, 54);
        b.shape(b.flag(), 21, 22, 34, 9, 62, 9, 75, 22, 48, 47);
        b.shape(GOLD, 48, 13, 56, 23, 48, 37, 40, 23);
        b.line(SLATE, 3, 45, 57, 52, 57);
        b.line(SLATE, 3, 45, 65, 51, 65);
        for (int i = 0; i < 2; i++) {
            b.line(INK, 5, 32, 42, 35, 45);
            b.shape(LIGHT, 36, 53, 19, 67, 9, 60, 14, 75, 26, 76, 39, 63);
            b.mirror();
        }
    }
}
