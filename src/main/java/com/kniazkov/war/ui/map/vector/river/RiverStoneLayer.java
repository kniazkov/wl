package com.kniazkov.war.ui.map.vector.river;

import java.awt.Color;
import java.awt.Shape;
import java.awt.geom.Path2D;

/** Одна грань или струя; исходные команды сохраняются независимо от трансформации. */
final class RiverStoneLayer {
    private final Color color;
    private final float opacity;
    private final String kind;
    private final String commands;
    private final double[] coordinates;
    private final boolean local;

    RiverStoneLayer(int rgb, float opacity, String kind, String commands, boolean local, double... coordinates) {
        color = new Color(rgb);
        this.opacity = opacity;
        this.kind = kind;
        this.commands = commands;
        this.local = local;
        this.coordinates = coordinates.clone();
    }

    Color color() {
        return color;
    }

    float opacity() {
        return opacity;
    }

    boolean local() {
        return local;
    }

    String kind() {
        return kind;
    }

    double[] coordinates() {
        return coordinates.clone();
    }

    Shape shape(RiverStoneWake wake) {
        var path = new Path2D.Double(Path2D.WIND_NON_ZERO, commands.length());
        int i = 0;
        for (int j = 0; j < commands.length(); j++) {
            switch (commands.charAt(j)) {
                case 'M' -> {
                    path.moveTo(coordinates[i], coordinates[i + 1]);
                    i += 2;
                }
                case 'L' -> {
                    path.lineTo(coordinates[i], coordinates[i + 1]);
                    i += 2;
                }
                case 'Q' -> {
                    path.quadTo(coordinates[i], coordinates[i + 1], coordinates[i + 2], coordinates[i + 3]);
                    i += 4;
                }
                case 'Z' -> path.closePath();
                default -> throw new IllegalStateException("Неизвестная команда грани речного камня");
            }
        }
        return local ? wake.transform().createTransformedShape(path) : path;
    }
}
