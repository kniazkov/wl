package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.ui.desk.Ink;
import java.awt.Color;
import java.awt.Graphics2D;

import static com.kniazkov.war.ui.map.Camera.TILE;

/** Знаки объектов. Художник видит только сведения наблюдателя. */
final class Landmarks {
    private final Inspection view;

    Landmarks(Inspection view) {
        this.view = view;
    }

    void draw(Graphics2D g, MapObject site) {
        var cell = site.origin();
        int x = cell.x() * TILE;
        int y = cell.y() * TILE;
        g.translate(x, y);
        g.setColor(new Color(0x263131));
        switch (site.type()) {
            case CASTLE -> castle(g, Ink.flag(view.ownerAt(cell).orElse(Owner.NEUTRAL)));
            case RUINS -> ruins(g, view.ruins(cell).orElseThrow() == RuinsInspectionView.TAKEN);
            case TEMPLE -> columns(g, Ink.IVORY);
            case LIBRARY -> columns(g, Ink.GOLD);
        }
        g.translate(-x, -y);
    }

    private void castle(Graphics2D g, Color color) {
        g.setColor(new Color(0, 0, 0, 60));
        g.fillOval(1, 48, 71, 23);
        g.setColor(Ink.NIGHT);
        g.fillRect(34, 2, 3, 28);
        g.fillPolygon(new int[] {35, 62, 35}, new int[] {1, 9, 18}, 3);
        g.setColor(color);
        g.fillPolygon(new int[] {36, 58, 36}, new int[] {3, 9, 15}, 3);
        tower(g, 23, 20, 26, color);
        g.setColor(Ink.NIGHT);
        g.fillRect(11, 38, 50, 26);
        g.setColor(Ink.IVORY);
        g.fillRect(14, 41, 44, 20);
        g.setColor(color);
        g.fillRect(14, 41, 44, 5);
        g.setColor(Ink.NIGHT);
        g.fillRoundRect(29, 47, 14, 21, 14, 14);
        tower(g, 4, 32, 19, color);
        tower(g, 49, 32, 19, color);
    }

    private void tower(Graphics2D g, int x, int y, int width, Color color) {
        g.setColor(Ink.NIGHT);
        g.fillRect(x, y, width, 33);
        g.setColor(Ink.IVORY);
        g.fillRect(x + 2, y + 2, width - 4, 28);
        g.setColor(color);
        g.fillRect(x + width - 7, y + 5, 5, 25);
        g.fillRect(x + 2, y + 3, width - 4, 5);
        g.setColor(Ink.NIGHT);
        g.fillRect(x + 5, y - 1, 3, 6);
        g.fillRect(x + width - 8, y - 1, 3, 6);
        g.fillRect(x + width / 2 - 3, y + 13, 3, 8);
    }

    private void ruins(Graphics2D g, boolean empty) {
        g.fillRoundRect(3, 6, 30, 26, 5, 5);
        g.setColor(empty ? Ink.DIM : new Color(0xA53F39));
        g.fillRect(5, 9, 26, 20);
        g.setColor(Ink.IVORY);
        g.fillRect(7, 12, 5, 15);
        g.fillRect(23, 20, 5, 7);
        g.fillRect(6, 10, 11, 4);
        g.fillRect(14, 24, 5, 3);
    }

    private void columns(Graphics2D g, Color color) {
        g.fillRect(3, 12, 30, 20);
        g.fillPolygon(new int[] {1, 18, 35}, new int[] {14, 2, 14}, 3);
        g.setColor(color);
        g.fillPolygon(new int[] {5, 18, 31}, new int[] {12, 5, 12}, 3);
        g.fillRect(5, 27, 26, 3);
        for (int i = 6; i <= 27; i += 10) {
            g.fillRect(i, 15, 4, 11);
        }
    }
}
