package com.kniazkov.war.ui.figure;

import static com.kniazkov.war.ui.figure.Brush.GOLD;
import static com.kniazkov.war.ui.figure.Brush.INK;
import static com.kniazkov.war.ui.figure.Brush.LEATHER;
import static com.kniazkov.war.ui.figure.Brush.LIGHT;
import static com.kniazkov.war.ui.figure.Brush.OCHRE;
import static com.kniazkov.war.ui.figure.Brush.SLATE;
import static com.kniazkov.war.ui.figure.Brush.STEEL;

/** Снаряжение, корабль и знак поединка. */
final class Artillery {
    private Artillery() {
    }

    static void ship(Brush b) {
        b.line(INK, 7, 45, 7, 45, 72);
        b.shape(b.flag(), 46, 5, 76, 11, 46, 18);
        b.shape(b.flag(), 18, 22, 72, 22, 80, 40, 78, 60, 18, 60, 24, 42);
        b.facet(b.flag().darker(), 64, 24, 70, 24, 77, 41, 76, 58, 24, 58, 65, 53, 69, 40);
        b.facet(LIGHT, 32, 24, 41, 24, 45, 43, 42, 58, 33, 58, 36, 44);
        b.facet(LIGHT, 53, 24, 62, 24, 66, 42, 64, 58, 55, 58, 57, 43);
        b.shape(LEATHER, 5, 59, 27, 67, 74, 67, 91, 52, 83, 77, 68, 87, 28, 87, 14, 79);
        b.line(GOLD, 4, 17, 72, 31, 77, 69, 77, 81, 69);
        b.line(STEEL, 4, 11, 87, 22, 84, 36, 88, 52, 84, 69, 88, 84, 84);
    }

    static void catapult(Brush b) {
        b.line(INK, 4, 17, 30, 21, 71);
        b.shape(OCHRE, 23, 68, 45, 22, 55, 22, 72, 68, 60, 68, 50, 39, 36, 68);
        b.disk(SLATE, 21, 18, 13);
        b.line(STEEL, 4, 15, 17, 18, 13, 23, 12);
        b.shape(OCHRE, 5, 24, 32, 24, 73, 56, 68, 64, 25, 34, 10, 34);
        b.shape(b.flag(), 7, 61, 88, 61, 88, 74, 7, 74);
        b.disk(GOLD, 48, 43, 6);
        for (int i = 0; i < 2; i++) {
            b.disk(LEATHER, 23, 76, 14);
            b.disk(GOLD, 23, 76, 6);
            b.mirror();
        }
    }

    static void swords(Brush b) {
        for (int i = 0; i < 2; i++) {
            b.shape(STEEL, 6, 6, 25, 11, 73, 59, 59, 73, 11, 25);
            b.facet(LIGHT, 10, 10, 66, 66, 59, 70, 13, 24);
            b.line(INK, 3, 16, 16, 64, 64);
            b.line(INK, 15, 64, 64, 83, 83);
            b.line(b.flag(), 8, 64, 64, 83, 83);
            b.disk(GOLD, 85, 85, 6);
            b.shape(GOLD, 48, 76, 76, 48, 85, 53, 73, 65, 65, 73, 53, 85);
            b.disk(b.flag(), 66, 66, 6);
            b.mirror();
        }
    }
}
