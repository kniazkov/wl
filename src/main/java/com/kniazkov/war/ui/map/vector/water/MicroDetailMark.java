package com.kniazkov.war.ui.map.vector.water;

import static com.kniazkov.war.ui.map.vector.water.BankPolygon.point;

/** Относительные команды SVG второго цикла, округлённые до десятых по отдельности. */
record MicroDetailMark(MicroDetailBand band, BankPolygon.Point start, BankPolygon.Point a,
                       BankPolygon.Point b, BankPolygon.Point c, BankPolygon.Point d, Kind kind) {
    private static final BankPolygon.Point ZERO = point(0, 0);
    private static final int AA = 4;

    static MicroDetailMark triangle(MicroDetailBand band, BankPolygon.Point start,
                                    BankPolygon.Point a, BankPolygon.Point b) {
        return new MicroDetailMark(band, start, a, b, ZERO, ZERO, Kind.TRIANGLE);
    }

    static MicroDetailMark polygon(MicroDetailBand band, BankPolygon.Point start,
                                   BankPolygon.Point a, BankPolygon.Point b,
                                   BankPolygon.Point c, BankPolygon.Point d) {
        return new MicroDetailMark(band, start, a, b, c, d, Kind.POLYGON);
    }

    static MicroDetailMark dash(BankPolygon.Point start, double length, double height, double slope) {
        return new MicroDetailMark(MicroDetailBand.WET_STREAK, start,
                point(length * .48, -height + slope * .55), point(length, slope),
                point(-length * .63, height * .45 - slope * .6), ZERO, Kind.DASH);
    }

    void append(ShoreDetailPath path) {
        path.moveTo(start.x() / 10.0, start.y() / 10.0);
        int firstX = start.x() + a.x();
        int firstY = start.y() + a.y();
        int secondX = second(start.x(), a.x(), b.x());
        int secondY = second(start.y(), a.y(), b.y());
        if (kind == Kind.DASH) {
            path.quadTo(firstX / 10.0, firstY / 10.0, secondX / 10.0, secondY / 10.0);
        } else {
            path.lineTo(firstX / 10.0, firstY / 10.0);
            path.lineTo(secondX / 10.0, secondY / 10.0);
        }
        if (kind != Kind.TRIANGLE) {
            path.lineTo((secondX + c.x()) / 10.0, (secondY + c.y()) / 10.0);
        }
        if (kind == Kind.POLYGON) {
            path.lineTo((secondX + c.x() + d.x()) / 10.0, (secondY + c.y() + d.y()) / 10.0);
        }
        path.close();
    }

    private int second(int startValue, int first, int secondOffset) {
        return startValue + secondOffset + (kind == Kind.DASH ? 0 : first);
    }

    ShorePlan footprint() {
        var x = extent(start.x(), a.x(), b.x(), c.x(), d.x());
        var y = extent(start.y(), a.y(), b.y(), c.y(), d.y());
        return new ShorePlan(x.minimum(), y.minimum(), x.maximum(), y.maximum());
    }

    private Extent extent(int origin, int first, int next, int third, int fourth) {
        int p1 = origin + first;
        int p2 = second(origin, first, next);
        int p3 = p2 + third;
        int p4 = p3 + fourth;
        int min = Math.min(origin, Math.min(p1, Math.min(p2, Math.min(p3, p4))));
        int max = Math.max(origin, Math.max(p1, Math.max(p2, Math.max(p3, p4))));
        // Выпуклая оболочка всех вершин и управляющей точки Q,
        // дополненная полным физическим пикселем при масштабе 1/4.
        return new Extent(Math.floorDiv(min, 10) - AA, Math.floorDiv(max + 9, 10) + AA + 1);
    }

    /** Тип относительной команды: M L L Z, M L L L L Z либо M Q L Z. */
    enum Kind {
        TRIANGLE, POLYGON, DASH
    }

    /** Полуоткрытый полный охват одной координаты. */
    private record Extent(int minimum, int maximum) {
    }
}
