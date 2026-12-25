package com.kniazkov.war.ui.figure;

import java.awt.Color;

import static com.kniazkov.war.ui.figure.Brush.GOLD;
import static com.kniazkov.war.ui.figure.Brush.INK;
import static com.kniazkov.war.ui.figure.Brush.LEATHER;
import static com.kniazkov.war.ui.figure.Brush.LIGHT;
import static com.kniazkov.war.ui.figure.Brush.OCHRE;
import static com.kniazkov.war.ui.figure.Brush.SKIN;
import static com.kniazkov.war.ui.figure.Brush.SLATE;
import static com.kniazkov.war.ui.figure.Brush.STEEL;

/** Силуэты чудовищ и стражей руин. */
final class Monsters {
    private static final Color GREEN = new Color(0x82BA67);
    private static final Color RED = new Color(0xCC473B);
    private static final Color PURPLE = new Color(0x795793);

    private Monsters() {
    }

    static void giant(Brush b) {
        b.mantle();
        b.shape(SKIN, 18, 30, 30, 12, 49, 8, 70, 19, 77, 45, 70, 70, 52, 81, 26, 74);
        b.shape(LEATHER, 15, 41, 12, 22, 32, 7, 53, 12, 67, 8, 75, 30, 58, 24, 53, 32, 33, 25);
        b.shape(LEATHER, 21, 47, 35, 57, 57, 55, 74, 44, 72, 71, 57, 77, 49, 87, 30, 78);
        b.eyes(LIGHT);
        b.line(GOLD, 4, 39, 67, 54, 65);
        b.line(INK, 10, 74, 82, 82, 37);
        b.line(OCHRE, 6, 74, 82, 82, 37);
        b.shape(SLATE, 68, 13, 91, 17, 86, 47, 63, 43);
        b.facet(STEEL, 72, 17, 87, 20, 85, 25, 70, 22);
        b.line(GOLD, 4, 68, 37, 84, 40);
    }

    static void orc(Brush b) {
        b.mantle();
        b.shape(GREEN, 24, 34, 30, 17, 48, 12, 66, 17, 72, 34, 92, 23, 80, 46, 69, 49, 67, 66,
                48, 76, 29, 66, 27, 49, 16, 46, 4, 23);
        b.facet(GREEN.darker(), 48, 27, 62, 24, 69, 37, 63, 64, 48, 73);
        b.shape(b.flag(), 24, 35, 26, 22, 43, 16, 53, 16, 69, 22, 72, 35, 48, 28);
        b.shape(b.flag(), 41, 24, 35, 12, 47, 4, 59, 9, 54, 24);
        b.eyes(GOLD);
        b.line(INK, 4, 35, 59, 48, 55, 61, 59);
        b.shape(LIGHT, 37, 63, 31, 51, 45, 60);
        b.shape(LIGHT, 59, 63, 65, 51, 51, 60);
        b.jewel();
    }

    static void minotaur(Brush b) {
        b.mantle();
        for (int i = 0; i < 2; i++) {
            b.shape(LIGHT, 37, 22, 18, 22, 6, 5, 6, 28, 17, 38, 37, 36);
            b.mirror();
        }
        b.shape(LEATHER, 17, 37, 30, 19, 48, 14, 66, 19, 79, 37, 61, 69, 35, 69);
        b.shape(b.flag(), 24, 30, 48, 15, 72, 30, 48, 41);
        b.eyes(GOLD);
        b.shape(OCHRE, 26, 62, 35, 52, 61, 52, 70, 62, 62, 74, 34, 74);
        b.line(INK, 5, 37, 61, 40, 63);
        b.line(INK, 5, 59, 61, 56, 63);
        b.line(INK, 9, 41, 69, 41, 78, 48, 82, 55, 78, 55, 69);
        b.line(GOLD, 5, 41, 69, 41, 78, 48, 82, 55, 78, 55, 69);
    }

    static void devil(Brush b) {
        b.mantle();
        b.shape(RED, 20, 30, 23, 5, 37, 24, 54, 20, 67, 5, 69, 39, 61, 60, 44, 74, 25, 58);
        b.facet(RED.darker(), 47, 27, 65, 18, 64, 44, 48, 69);
        b.eyes(GOLD);
        b.shape(INK, 29, 53, 47, 59, 63, 53, 46, 88);
        b.facet(LIGHT, 36, 58, 55, 58, 47, 64);
        b.line(INK, 7, 78, 82, 83, 13);
        b.line(INK, 6, 73, 21, 73, 35, 82, 42, 91, 35, 92, 21);
        b.line(GOLD, 3, 78, 82, 83, 13);
        b.line(GOLD, 3, 73, 21, 73, 35, 82, 42, 91, 35, 92, 21);
    }

    static void demon(Brush b) {
        b.mantle();
        for (int i = 0; i < 2; i++) {
            b.shape(PURPLE, 30, 54, 9, 27, 4, 69, 16, 59, 20, 72, 32, 66);
            b.shape(GOLD, 43, 33, 19, 26, 20, 10, 36, 4, 31, 16, 48, 23);
            b.mirror();
        }
        b.shape(SLATE, 18, 34, 48, 15, 78, 34, 66, 66, 48, 81, 30, 66);
        b.shape(PURPLE, 28, 30, 48, 17, 68, 30, 48, 46);
        b.eyes(GOLD);
        b.shape(INK, 31, 56, 65, 56, 48, 72);
        b.facet(LIGHT, 36, 57, 46, 57, 43, 64);
        b.facet(LIGHT, 50, 57, 60, 57, 53, 64);
        b.facet(GOLD, 48, 22, 54, 29, 48, 37, 42, 29);
    }

    static void dragon(Brush b) {
        b.shape(b.flag(), 13, 83, 6, 35, 29, 42, 20, 20, 57, 38, 64, 74, 44, 90);
        b.line(INK, 3, 11, 42, 29, 66, 28, 47);
        b.shape(GOLD, 41, 38, 22, 9, 48, 19, 62, 6, 63, 33);
        b.shape(GREEN, 20, 81, 37, 51, 28, 26, 54, 19, 67, 25, 73, 38, 90, 43, 87, 55,
                64, 50, 80, 63, 70, 69, 53, 58, 61, 80, 41, 90);
        b.facet(GREEN.darker(), 25, 80, 44, 51, 35, 31, 49, 37, 50, 58, 36, 85);
        b.shape(GOLD, 47, 28, 66, 35, 61, 42, 53, 39);
        b.line(INK, 3, 59, 34, 59, 38);
        b.line(INK, 4, 81, 45, 82, 45);
        b.facet(LIGHT, 73, 53, 81, 55, 76, 60);
        b.line(GOLD, 4, 49, 62, 52, 75, 48, 83);
    }
}
