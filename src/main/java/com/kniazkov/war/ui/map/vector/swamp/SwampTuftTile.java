package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.Shoreline;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;

/** Неперекрывающиеся четырёхклеточные области с запасом для листьев и конфликтов. */
record SwampTuftTile(int column, int row) {
    static final int PIXELS = 144;
    private static final int PAINT = 32;
    private static final int COLLISION = 40;
    private static final int FIELD = 112;
    // Корни отстоят не более 32 px; полный силуэт (включая штрих)
    // не выходит за 24 px от корня. 64 px + 2 физических пикселя
    // сохраняют всю кривую и сглаживание за краем копируемого ядра.
    private static final int RASTER_HALO = 64;

    ShorePlan core() {
        return new ShorePlan(column * PIXELS, row * PIXELS, (column + 1) * PIXELS + 1, (row + 1) * PIXELS + 1);
    }

    ShorePlan field() {
        return expand(FIELD);
    }

    ShorePlan candidates() {
        return expand(COLLISION);
    }

    boolean paints(SwampTuft tuft) {
        var area = expand(PAINT);
        return tupleInside(tuft, area);
    }

    boolean considers(SwampTuft tuft) {
        return tupleInside(tuft, candidates());
    }

    private static boolean tupleInside(SwampTuft tuft, ShorePlan area) {
        return tuft.x() >= area.left() && tuft.x() < area.right()
                && tuft.y() >= area.top() && tuft.y() < area.bottom();
    }

    private ShorePlan expand(int margin) {
        var c = core();
        return new ShorePlan(c.left() - margin, c.top() - margin, c.right() + margin, c.bottom() + margin);
    }

    Rectangle bounds(AffineTransform t) {
        var c = core();
        int x = Math.toIntExact(Math.round(c.left() * t.getScaleX() + t.getTranslateX()));
        int y = Math.toIntExact(Math.round(c.top() * t.getScaleY() + t.getTranslateY()));
        int right = Math.toIntExact(Math.round((c.right() - 1) * t.getScaleX() + t.getTranslateX()));
        int bottom = Math.toIntExact(Math.round((c.bottom() - 1) * t.getScaleY() + t.getTranslateY()));
        return new Rectangle(x, y, right - x, bottom - y);
    }

    static int padding(double scale) {
        return (int) Math.ceil(RASTER_HALO * scale) + 2;
    }

    static long scratchBytes() {
        var tile = new SwampTuftTile(0, 0);
        var f = tile.field();
        var candidates = tile.candidates();
        // 18 per owner plus at most one per 2x2 logical shoreline points.
        long owners = (Math.ceilDiv(candidates.width(), 36) + 4L)
                * (Math.ceilDiv(candidates.height(), 36) + 4L);
        long count = 18 * owners + (long) Math.ceilDiv(candidates.width(), 2)
                * Math.ceilDiv(candidates.height(), 2);
        long selection = 320 * count;
        // Retain at most one tuft's 2+16+5*4 paths while painting. Conservatively
        // include both signed-distance snapshots and neighborhood index.
        long side = 2L * PIXELS + 2 + 2L * padding(2);
        return SwampField.bytes(f) + 2 * Shoreline.scratchBytes(f)
                + SwampNeighborhood.bytes(f) + selection + 65536 + 4 * side * side;
    }
}
