package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.StackMarker;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.figure.Figure;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

import static com.kniazkov.war.ui.map.Camera.TILE;

/** Пиктограмма старшего воина и численность всего стека на основной карте. */
final class ArmyIcons {
    private static final int FIGURE = TILE - 8;
    private static final Font DIGITS = new Font(Font.SANS_SERIF, Font.BOLD, 11);
    private final Map<Portrait, BufferedImage> images = new HashMap<>();

    void draw(Graphics2D g, StackMarker marker, UnitType leader) {
        int x = marker.origin().x() * TILE;
        int y = marker.origin().y() * TILE;
        int dx = marker.garrison() ? TILE / 2 : -3;
        int dy = marker.garrison() ? TILE / 2 : 3;
        var portrait = new Portrait(leader, marker.owner());
        var image = images.computeIfAbsent(portrait, Portrait::render);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(image, x + dx, y + dy, TILE, TILE, null);
        int right = x + (marker.garrison() ? 2 * TILE : TILE) - 1;
        count(g, right, y + (marker.garrison() ? 16 : 1), marker.size(), Ink.flag(marker.owner()));
    }

    private void count(Graphics2D g, int right, int y, int size, Color flag) {
        String text = Integer.toString(size);
        g.setFont(DIGITS);
        // Справа от фигуры остаётся 21 пиксель вместе с рамкой и полями числа.
        int measured = g.getFontMetrics().stringWidth(text);
        int width = Math.min(14, measured);
        if (measured > width) {
            g.setFont(DIGITS.deriveFont(AffineTransform.getScaleInstance((double) width / measured, 1)));
        }
        int x = right - width - 5;
        g.setColor(Ink.IVORY);
        g.fillRoundRect(x - 1, y - 1, width + 7, 15, 6, 6);
        g.setColor(Ink.NIGHT);
        g.fillRoundRect(x, y, width + 5, 13, 5, 5);
        g.setColor(flag);
        g.fillRoundRect(x + 1, y + 1, width + 3, 11, 4, 4);
        int light = flag.getRed() * 3 + flag.getGreen() * 6 + flag.getBlue();
        g.setColor(light < 1250 ? Color.WHITE : Color.BLACK);
        g.drawString(text, x + 2, y + 11);
    }

    /** Двойное разрешение сохраняет детали при увеличении интерфейса до 200 %. */
    private record Portrait(UnitType type, Owner owner) {
        BufferedImage render() {
            var image = new BufferedImage(TILE * 2, TILE * 2, BufferedImage.TYPE_INT_ARGB);
            var g = image.createGraphics();
            try {
                Ink.smooth(g);
                Figure.draw(g, type, Ink.flag(owner), TILE, TILE, FIGURE * 2);
                var edge = silhouette(image);
                g.setComposite(AlphaComposite.DstOver);
                for (int dx = -2; dx <= 2; dx += 2) {
                    for (int dy = -2; dy <= 2; dy += 2) {
                        g.drawImage(edge, dx, dy, null);
                    }
                }
            } finally {
                g.dispose();
            }
            return image;
        }

        private BufferedImage silhouette(BufferedImage source) {
            var edge = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
            var g = edge.createGraphics();
            try {
                g.drawImage(source, 0, 0, null);
                g.setComposite(AlphaComposite.SrcIn);
                g.setColor(Ink.IVORY);
                g.fillRect(0, 0, source.getWidth(), source.getHeight());
            } finally {
                g.dispose();
            }
            return edge;
        }
    }
}
