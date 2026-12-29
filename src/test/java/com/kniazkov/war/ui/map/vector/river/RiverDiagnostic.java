package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Независимый диагностический вывод контуров на клетках; не художник игры. */
final class RiverDiagnostic {
    private static final int TILE = 36;
    private static final int CHANNEL = new Color(26, 133, 177).getRGB();
    private static final int BANK = new Color(246, 230, 164).getRGB();

    private RiverDiagnostic() {
    }

    /** Запуск из test-classes, аргумент — существующий каталог снимков. */
    public static void main(String[] args) throws IOException {
        var directory = Path.of(args[0]);
        for (int mode = 0; mode < 3; mode++) {
            var map = RiverCases.reference(mode);
            for (int scale : new int[]{1, 3}) {
                write(map, new Rectangle(0, 0, 16, 10), scale,
                        directory.resolve("river-" + mode + "-" + scale + ".png"));
            }
        }
        write(RiverCases.mixed().build(), new Rectangle(10, 10, 13, 12), 2, directory.resolve("seam.png"));
        write(RiverCases.mixed().build(), new Rectangle(27, 8, 8, 11), 2, directory.resolve("bridges.png"));
    }

    private static void write(WorldMap map, Rectangle area, int scale, Path file) throws IOException {
        var river = RiverCases.geometry(map);
        int width = area.width * TILE * scale;
        int height = area.height * TILE * scale;
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double u = (double) x / scale + area.x * TILE;
                double v = (double) y / scale + area.y * TILE;
                var cell = new Cell((int) u / TILE, (int) v / TILE);
                var sample = river.sample(u, v);
                image.setRGB(x, y, pixel(map.terrain(cell), sample));
            }
        }
        grid(image, map, area, scale);
        ImageIO.write(image, "png", file.toFile());
    }

    private static int pixel(Terrain terrain, RiverSample sample) {
        if (Math.abs(sample.distance()) <= .65) {
            return BANK;
        }
        if (sample.wet()) {
            return CHANNEL;
        }
        return terrainColor(terrain);
    }

    private static int terrainColor(Terrain terrain) {
        return switch (terrain) {
            case WATER -> new Color(75, 172, 200).getRGB();
            case RIVER -> new Color(171, 200, 177).getRGB();
            case PLAIN -> new Color(225, 222, 192).getRGB();
            case FOREST -> new Color(128, 172, 126).getRGB();
            case HILLS -> new Color(185, 196, 129).getRGB();
            case MOUNTAINS -> new Color(190, 186, 179).getRGB();
            case SWAMP -> new Color(148, 158, 119).getRGB();
        };
    }

    private static void grid(BufferedImage image, WorldMap map, Rectangle area, int scale) {
        int step = TILE * scale;
        var pen = image.createGraphics();
        try {
            pen.setColor(new Color(52, 65, 65, 75));
            for (int x = 0; x < image.getWidth(); x += step) {
                pen.drawLine(x, 0, x, image.getHeight());
            }
            for (int y = 0; y < image.getHeight(); y += step) {
                pen.drawLine(0, y, image.getWidth(), y);
            }
            pen.setStroke(new BasicStroke(scale));
            for (int y = 0; y < area.height; y++) {
                for (int x = 0; x < area.width; x++) {
                    var cell = new Cell(x + area.x, y + area.y);
                    if (map.terrain(cell) == Terrain.RIVER) {
                        int cx = x * step + step / 2;
                        int cy = y * step + step / 2;
                        pen.setColor(map.hasBridge(cell) ? Color.ORANGE : Color.WHITE);
                        pen.drawOval(cx - 2 * scale, cy - 2 * scale, 4 * scale, 4 * scale);
                    }
                }
            }
        } finally {
            pen.dispose();
        }
    }
}
