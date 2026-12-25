package com.kniazkov.war.ui.menu;

import com.kniazkov.war.ui.desk.Ink;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.image.BufferedImage;
import java.util.SplittableRandom;

/** Заставка с крепостью. Рисуется один раз при смене размера, без запуска генератора партии. */
final class Horizon {
    private final SplittableRandom random = new SplittableRandom(37);
    private final BufferedImage image;
    private final Graphics2D pen;

    Horizon(int width, int height) {
        image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        pen = image.createGraphics();
        try {
            Ink.smooth(pen);
            pen.scale(width / 760.0, height / 600.0);
            sky();
            hills();
            fortress();
            foreground();
        } finally {
            pen.dispose();
        }
    }

    BufferedImage image() {
        return image;
    }

    private void sky() {
        pen.setPaint(new GradientPaint(0, 0, new Color(0x5A9295), 0, 275, new Color(0xFFCC88)));
        pen.fillRect(0, 0, 760, 600);
        pen.setColor(new Color(0xFFF0B7));
        pen.fillOval(102, 88, 176, 176);
        pen.setColor(new Color(0xFFEDBF));
        pen.drawOval(96, 82, 188, 188);
        for (int i = 0; i < 37; i++) {
            int x = random.nextInt(-80, 750);
            int y = random.nextInt(83, 250);
            int length = random.nextInt(35, 180);
            pen.setColor(new Color(255, 237, 191, 95));
            pen.fillRoundRect(x, y, length, 3, 3, 3);
        }
        for (int i = 0; i < 8; i++) {
            int x = random.nextInt(255, 370);
            int y = random.nextInt(68, 128);
            int r = random.nextInt(4, 12);
            polygon(0x2F5253, x - r, y - 3, x, y, x + r, y - 4, x, y + 2);
        }
    }

    private void hills() {
        polygon(0xA1AAA0, 0, 168, 44, 208, 111, 163, 185, 239, 312, 150, 410, 255,
                603, 184, 651, 211, 760, 100, 760, 430, 0, 430);
        polygon(0xF4D69F, 205, 225, 312, 150, 289, 188, 296, 186, 268, 215, 274, 192);
        polygon(0xF4D69F, 71, 192, 111, 163, 99, 188, 100, 177);
        ridge(0x759593, 255, 50, 14);
        ridge(0x527B7A, 308, 43, 18);
        ridge(0x386263, 362, 42, 26);
        pen.setPaint(new GradientPaint(0, 366, new Color(0xFCD194), 0, 572, new Color(0x438082)));
        pen.fillRect(0, 382, 760, 218);
        for (int i = 0; i < 300; i++) {
            int x = random.nextInt(0, 700);
            int y = random.nextInt(385, 556);
            pen.setColor(new Color(253, 231, 161, 125));
            pen.fillRect(x, y, random.nextInt(3, 51), random.nextInt(1, 4));
        }
    }

    private void ridge(int color, int level, int height, int trees) {
        for (int x = 0; x < 765; x += 3) {
            int y = level + (int) (height * Math.sin(x / 85.0 - level) + 10 * Math.sin(x / 32.0));
            pen.setColor(new Color(color));
            pen.fillRect(x, y, 4, 600 - y);
            pine(x, y + 4, random.nextInt(6, trees), color);
        }
    }

    private void fortress() {
        polygon(0x284D52, 211, 439, 290, 391, 301, 353, 382, 305, 403, 266, 495, 241,
                625, 270, 703, 312, 760, 281, 760, 600, 635, 600, 427, 441);
        polygon(0xC78456, 275, 399, 320, 355, 358, 352, 326, 374, 335, 379);
        polygon(0xC78456, 370, 321, 415, 271, 577, 274, 482, 284, 437, 318, 448, 294);
        tower(431, 145, 50, 146);
        tower(562, 142, 44, 138);
        tower(489, 125, 68, 161);
        tower(521, 176, 42, 115);
        tower(382, 216, 31, 96);
        tower(619, 222, 35, 82);
        polygon(0x173940, 378, 266, 544, 224, 636, 258, 636, 307, 537, 274, 376, 312);
        polygon(0xE9AC68, 378, 266, 544, 224, 544, 263, 378, 302);
        for (int i = 0; i < 15; i++) {
            int y = 259 - 3 * i;
            pen.fillRect(381 + 11 * i, y, 7, 10);
        }
        tower(414, 239, 31, 74);
        tower(478, 216, 43, 70);
        tower(574, 225, 35, 67);
        for (int i = 0; i < 110; i++) {
            int x = random.nextInt(365, 761);
            int y = 427 - (int) (Math.abs(Math.cos(x / 89.0)) * 62);
            pine(x, y, random.nextInt(17, 73), 0x22474B);
        }
    }

    private void tower(int x, int y, int w, int h) {
        int top = y - w;
        int left = x - w / 2;
        pen.setColor(new Color(0x183840));
        pen.fillRect(x - 1, top - 29, 2, 40);
        polygon(0xB03928, x, top - 29, x + w, top - 22, x, top - 15);
        pen.setColor(new Color(0x1E4249));
        pen.fillRect(left, y, w, h);
        pen.setColor(new Color(0xFFD88D));
        pen.fillRect(left, y, w / 3, h);
        pen.setColor(new Color(0xBA7043));
        pen.fillRect(left + w / 3, y, w / 5, h);
        polygon(0x172F37, x, top, left - 5, y + 5, x + w / 2 + 5, y + 5);
        polygon(0xAC472F, x, top, left - 5, y + 5, x - w / 7, y + 5);
        for (int i = 14; i < h - 20; i += 24) {
            pen.setColor(Ink.NIGHT);
            pen.fillRoundRect(left + w / 6, y + i, 4, 11, 4, 4);
            pen.setColor(Ink.GOLD);
            pen.fillRoundRect(x + w / 5, y + i, 4, 11, 4, 4);
        }
    }

    private void foreground() {
        for (int i = 0; i < 180; i++) {
            int x = random.nextInt(0, 770);
            int y = 572 - (int) (Math.abs(x - 340) * 0.34);
            pine(x, y + 5, random.nextInt(26, 100), 0x1C4144);
            pen.fillRect(x, y, 32, 600 - y);
        }
        for (int i = 0; i < 56; i++) {
            int x = random.nextInt(-15, 785);
            pine(x, 621, random.nextInt(70, 140) + (x - 340) * (x - 340) / 650, 0x102C32);
        }
        pine(38, 552, 300, 0x102C32);
        pine(716, 549, 337, 0x102C32);
        for (int i = 0; i < 49000; i++) {
            pen.setColor(new Color(252, 230, 171, random.nextInt(4, 22)));
            pen.fillRect(random.nextInt(760), random.nextInt(600), 1, 1);
        }
    }

    private void pine(int x, int y, int size, int color) {
        pen.setColor(new Color(color));
        pen.fillRect(x - size / 52, y - size / 2, 1 + size / 27, size / 2);
        for (int i = 0; i < 5; i++) {
            int w = 1 + size * (5 + i * 3) / 100;
            int top = y - size + size * i / 8;
            polygon(color, x, top, x - w, top + size / 3, x, top + size / 4, x + w, top + size / 3);
        }
    }

    private void polygon(int color, int... coords) {
        var shape = new Polygon();
        for (int i = 0; i < coords.length; i += 2) {
            shape.addPoint(coords[i], coords[i + 1]);
        }
        pen.setColor(new Color(color));
        pen.fillPolygon(shape);
    }
}
