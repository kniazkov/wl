package com.kniazkov.war.ui.figure;

import static com.kniazkov.war.ui.figure.Brush.GOLD;
import static com.kniazkov.war.ui.figure.Brush.INK;
import static com.kniazkov.war.ui.figure.Brush.LIGHT;
import static com.kniazkov.war.ui.figure.Brush.OCHRE;
import static com.kniazkov.war.ui.figure.Brush.SKIN;
import static com.kniazkov.war.ui.figure.Brush.SLATE;
import static com.kniazkov.war.ui.figure.Brush.STEEL;

/** Пехота, рыцарь и волшебник. */
final class Warriors {
    private Warriors() {
    }

    static void spearman(Brush b) {
        b.mantle();
        b.shape(SKIN, 28, 30, 66, 30, 63, 54, 53, 65, 41, 65, 30, 54);
        b.facet(OCHRE, 48, 36, 64, 34, 61, 53, 52, 63, 48, 63);
        b.line(INK, 4, 37, 42, 37, 45);
        b.line(INK, 4, 57, 42, 57, 45);
        b.line(INK, 3, 43, 55, 51, 55);
        b.shape(STEEL, 23, 33, 28, 19, 46, 9, 64, 17, 70, 32, 63, 37, 30, 37);
        b.facet(LIGHT, 29, 29, 34, 20, 45, 15, 41, 27);
        b.shape(b.flag(), 20, 31, 47, 26, 73, 31, 73, 37, 47, 34, 20, 37);
        b.shape(GOLD, 44, 13, 49, 13, 50, 42, 46, 47, 43, 40);
        b.line(INK, 8, 77, 21, 86, 85);
        b.line(OCHRE, 4, 77, 21, 86, 85);
        b.shape(STEEL, 75, 4, 86, 24, 78, 31, 69, 25);
        b.facet(LIGHT, 76, 11, 77, 28, 72, 24);
        b.disk(b.flag(), 23, 69, 19);
        b.disk(GOLD, 23, 69, 8);
        b.line(LIGHT, 3, 11, 65, 14, 60, 19, 57);
    }

    static void archer(Brush b) {
        b.line(INK, 5, 65, 67, 82, 16);
        b.shape(GOLD, 75, 35, 76, 16, 86, 6, 87, 24);
        b.mantle();
        b.shape(b.flag(), 14, 60, 26, 23, 47, 7, 62, 16, 72, 35, 79, 63, 55, 74, 35, 70);
        b.facet(b.flag().darker(), 52, 14, 66, 36, 61, 59, 76, 61, 65, 24);
        b.line(LIGHT, 3, 27, 38, 31, 26, 46, 14);
        b.shape(INK, 28, 51, 33, 36, 48, 26, 64, 38, 68, 54, 49, 69);
        b.eyes(GOLD);
        b.shape(b.flag(), 29, 55, 49, 49, 71, 56, 46, 79);
        b.line(GOLD, 3, 39, 58, 48, 55, 58, 57);
        b.line(INK, 3, 9, 13, 8, 84);
        b.line(INK, 9, 8, 12, 21, 27, 26, 46, 21, 69, 8, 84);
        b.line(OCHRE, 5, 8, 12, 21, 27, 26, 46, 21, 69, 8, 84);
        b.line(GOLD, 5, 26, 42, 26, 54);
    }

    static void infantry(Brush b) {
        b.mantle();
        b.shape(SLATE, 22, 24, 30, 12, 48, 8, 66, 12, 74, 24, 70, 60, 48, 74, 26, 60);
        b.shape(STEEL, 21, 23, 48, 28, 75, 23, 76, 35, 48, 43, 20, 35);
        b.shape(INK, 25, 34, 48, 38, 71, 34, 69, 44, 48, 47, 27, 44);
        b.shape(STEEL, 28, 45, 48, 49, 68, 45, 68, 59, 48, 73, 28, 59);
        b.facet(SLATE, 48, 51, 66, 48, 66, 58, 48, 70);
        b.line(INK, 3, 39, 53, 39, 59);
        b.line(INK, 3, 56, 53, 56, 59);
        b.shape(b.flag(), 43, 10, 53, 10, 53, 42, 48, 53, 43, 42);
        b.shape(b.flag(), 6, 53, 23, 47, 40, 53, 37, 76, 23, 89, 8, 76);
        b.line(GOLD, 5, 23, 58, 23, 77);
        b.line(GOLD, 5, 15, 65, 31, 65);
        b.shape(LIGHT, 83, 13, 90, 29, 83, 63, 73, 62, 74, 27);
        b.line(INK, 8, 77, 63, 74, 82);
        b.line(GOLD, 6, 66, 60, 89, 64);
    }

    static void knight(Brush b) {
        b.mantle();
        for (int i = 0; i < 2; i++) {
            b.shape(STEEL, 6, 71, 13, 57, 30, 54, 36, 66, 25, 82);
            b.facet(LIGHT, 12, 69, 17, 60, 29, 58, 23, 64);
            b.mirror();
        }
        b.shape(b.flag(), 39, 28, 34, 14, 19, 10, 39, 4, 61, 7, 82, 23, 62, 20, 53, 31);
        b.line(GOLD, 3, 44, 9, 55, 11, 62, 15);
        b.shape(STEEL, 21, 38, 30, 24, 48, 17, 66, 24, 75, 38, 66, 64, 48, 76, 30, 64);
        b.facet(LIGHT, 26, 36, 33, 26, 46, 21, 41, 34);
        b.facet(SLATE, 50, 22, 64, 26, 72, 39, 64, 62, 48, 72);
        b.shape(INK, 20, 36, 48, 42, 76, 36, 68, 49, 48, 54, 28, 49);
        b.line(LIGHT, 3, 30, 43, 40, 46);
        b.line(LIGHT, 3, 56, 46, 66, 43);
        b.shape(GOLD, 48, 22, 55, 36, 48, 61, 41, 36);
        b.jewel();
    }

    static void wizard(Brush b) {
        b.mantle();
        b.shape(LIGHT, 23, 42, 70, 42, 69, 65, 61, 60, 61, 75, 55, 71, 45, 91, 29, 66, 25, 69);
        b.facet(STEEL, 45, 85, 49, 58, 64, 57, 54, 65, 55, 70);
        b.shape(SKIN, 29, 38, 65, 38, 59, 56, 48, 62, 35, 56);
        b.line(INK, 4, 38, 47, 41, 48);
        b.line(INK, 4, 53, 48, 56, 47);
        b.shape(b.flag(), 13, 43, 27, 32, 46, 5, 68, 11, 55, 17, 65, 31, 77, 43, 48, 39);
        b.line(GOLD, 5, 31, 30, 46, 27, 62, 30);
        b.line(INK, 9, 81, 39, 77, 84);
        b.line(OCHRE, 5, 81, 39, 77, 84);
        b.shape(GOLD, 82, 17, 92, 33, 81, 47, 71, 32);
        b.facet(LIGHT, 82, 23, 81, 42, 75, 32);
    }
}
