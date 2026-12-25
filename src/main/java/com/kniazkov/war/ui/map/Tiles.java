package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.desk.Ink;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.image.BufferedImage;
import java.util.SplittableRandom;

import static com.kniazkov.war.ui.map.Camera.TILE;

/** Небольшой атлас вариантов рельефа. Выбор рисунка зависит только от клетки, не от игровых бросков. */
final class Tiles {
    private static final int COUNT = 12;
    private final BufferedImage[][] atlas = new BufferedImage[Terrain.values().length][COUNT];

    Tiles() {
        for (var type : Terrain.values()) {
            for (int variant = 0; variant < COUNT; variant++) {
                atlas[type.ordinal()][variant] = draw(type, variant);
            }
        }
    }

    static Color color(Terrain terrain) {
        int rgb = switch (terrain) {
            case FOREST -> 0x57835B;
            case HILLS -> 0xCD9B5E;
            case PLAIN -> 0xDDD38D;
            case SWAMP -> 0x8CA58A;
            case MOUNTAINS -> 0x857877;
            case RIVER, WATER -> 0x438A9E;
        };
        return new Color(rgb);
    }

    BufferedImage tile(Terrain type, int x, int y) {
        int seed = x * 449 + y * 127 + x * y * 31;
        return atlas[type.ordinal()][seed % COUNT];
    }

    private BufferedImage draw(Terrain type, int variant) {
        var tile = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_RGB);
        var r = new SplittableRandom(245L * type.ordinal() + variant);
        var g = tile.createGraphics();
        try {
            Ink.smooth(g);
            g.setColor(color(type));
            g.fillRect(0, 0, TILE, TILE);
            texture(g, r);
            switch (type) {
                case FOREST -> grove(g, r);
                case HILLS -> hills(g, r);
                case MOUNTAINS -> ridge(g, r);
                case WATER, RIVER -> ripples(g, r);
                case SWAMP -> marsh(g, r);
                case PLAIN -> grass(g, r);
            }
        } finally {
            g.dispose();
        }
        return tile;
    }

    private void texture(Graphics2D g, SplittableRandom r) {
        for (int i = 0; i < 55; i++) {
            g.setColor(i % 2 == 0 ? new Color(34, 32, 14, 11) : new Color(255, 255, 195, 24));
            g.fillOval(r.nextInt(TILE), r.nextInt(TILE), r.nextInt(1, 6), 2);
        }
    }

    private void grove(Graphics2D g, SplittableRandom r) {
        for (int i = 0; i < 8; i++) {
            int x = 5 + i % 3 * 12 + (i / 3 == 1 ? 3 : 0) + r.nextInt(-2, 3);
            int y = 11 + i / 3 * 11 + r.nextInt(-2, 3);
            int h = r.nextInt(10, 16);
            g.setColor(new Color(0x285946));
            g.fillOval(x - 6, y - 1, 13, 4);
            g.setColor(new Color(0x173D38));
            g.fillRect(x - 1, y - 3, 2, 6);
            triangle(g, x - 6, y, x, y - h, x + 6, y);
            triangle(g, x - 5, y - 4, x, y - h - 2, x + 5, y - 4);
            g.setColor(new Color(i % 3 == 0 ? 0x90AD65 : 0x629456));
            triangle(g, x - 6, y - 1, x, y - h, x, y - 3);
            triangle(g, x - 4, y - 5, x, y - h - 1, x, y - 6);
        }
    }

    private void ridge(Graphics2D g, SplittableRandom r) {
        int x = r.nextInt(10, 27);
        int y = r.nextInt(26, 36);
        peak(g, x < 18 ? 27 : 8, y - 4, r.nextInt(10, 15), r.nextInt(11, y - 3));
        peak(g, x, y, r.nextInt(15, 24), y - r.nextInt(1, 9));
        if (r.nextBoolean()) {
            peak(g, x < 18 ? 23 : 11, 35, 12, r.nextInt(10, 18));
        }
    }

    private void peak(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(new Color(0x453F4B));
        triangle(g, x - w, y, x + w, y, x, y - h);
        g.setColor(new Color(0xB2A49A));
        triangle(g, x - w, y, x, y - h, x - 4, y - 4);
        g.setColor(new Color(0x68606B));
        triangle(g, x, y - h + 2, x + w, y, x + 4, y - 3);
        g.setColor(new Color(0xFFF2CD));
        int edge = y - h + h / 3;
        triangle(g, x - w / 3, edge, x, y - h, x + w / 3, edge);
        triangle(g, x - w / 3, edge, x + 2, edge - 3, x - 1, edge + 3);
    }

    private void hills(Graphics2D g, SplittableRandom r) {
        for (int i = 0; i < 3; i++) {
            int x = i == 2 ? 5 : 17 * i - 2;
            x += r.nextInt(-3, 4);
            int y = i == 2 ? r.nextInt(13, 22) : r.nextInt(0, 10);
            g.setColor(new Color(0x996A49));
            g.fillArc(x, y, 24, 25, 0, 180);
            g.setColor(new Color(0xE5BC70));
            g.fillArc(x, y, 20, 22, 0, 180);
            g.setColor(new Color(0xF8D893));
            g.drawArc(x + 2, y + 2, 17, 20, 75, 85);
        }
    }

    private void ripples(Graphics2D g, SplittableRandom r) {
        for (int i = 0; i < 5; i++) {
            int x = r.nextInt(2, 26);
            int y = r.nextInt(2, 33);
            g.setColor(new Color(0x2F738B));
            g.drawArc(x, y, 8, 4, 204, 130);
            g.setColor(new Color(0x73B3B5));
            g.drawArc(x, y - 1, 8, 4, 204, 130);
        }
    }

    private void marsh(Graphics2D g, SplittableRandom r) {
        for (int i = 0; i < 4; i++) {
            int x = r.nextInt(6, 29);
            int y = r.nextInt(10, 33);
            g.setColor(new Color(0x497A71));
            g.fillOval(x - 7, y - 1, 15, 3);
            g.setColor(new Color(0x465C41));
            g.drawLine(x, y, x - 2, y - 8);
            g.drawLine(x, y, x + 3, y - 6);
            g.setColor(new Color(0xF6D482));
            g.fillRect(x - 2, y - 9, 2, 4);
        }
    }

    private void grass(Graphics2D g, SplittableRandom r) {
        g.setColor(new Color(0xB0AE68));
        for (int i = 0; i < 2; i++) {
            int x = r.nextInt(4, 32);
            int y = r.nextInt(4, 31);
            g.drawLine(x, y, x - 2, y - 3);
            g.drawLine(x + 2, y, x + 3, y - 2);
        }
    }

    private void triangle(Graphics2D g, int... vertices) {
        var polygon = new Polygon();
        for (int i = 0; i < vertices.length; i += 2) {
            polygon.addPoint(vertices[i], vertices[i + 1]);
        }
        g.fillPolygon(polygon);
    }
}
