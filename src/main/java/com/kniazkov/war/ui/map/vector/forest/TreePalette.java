package com.kniazkov.war.ui.map.vector.forest;

import java.awt.Color;
import java.util.List;

/** Точные восемь оттенков четырёх лиственных и трёх хвойных палитр макета. */
final class TreePalette {
    private static final List<List<Color>> OAK = List.of(
            colors(0x123523, 0x16452b, 0x1e5931, 0x2e7135, 0x438839, 0x64a343, 0x8cba4f, 0xb0cf65),
            colors(0x103329, 0x134430, 0x1a5734, 0x236b38, 0x35833d, 0x509b42, 0x75b44d, 0xa4ca69),
            colors(0x1a3921, 0x244b23, 0x315e25, 0x46762e, 0x5d8d32, 0x7da43a, 0x97bb49, 0xb6d565),
            colors(0x0d3229, 0x133f32, 0x145131, 0x1f6539, 0x30783c, 0x448e40, 0x68a947, 0x92bf59));
    private static final List<List<Color>> SPRUCE = List.of(
            colors(0x0c3027, 0x113d2d, 0x134c33, 0x1c6139, 0x2d743b, 0x478f44, 0x72ab4a, 0x99bd5c),
            colors(0x0b2e2a, 0x103d32, 0x184e3b, 0x21634a, 0x327955, 0x488e5b, 0x6ba964, 0x95c774),
            colors(0x0f3322, 0x184329, 0x225831, 0x2d6a34, 0x438139, 0x60973f, 0x83b346, 0xabc958));

    private TreePalette() {
    }

    static List<Color> oak(int index) {
        return OAK.get(index % OAK.size());
    }

    static List<Color> spruce(int index) {
        return SPRUCE.get(index % SPRUCE.size());
    }

    private static List<Color> colors(int... values) {
        return java.util.Arrays.stream(values).mapToObj(Color::new).toList();
    }
}
