package com.kniazkov.war.ui.map.vector.river;

/** Единый исходный масштаб эллиптических координат всех граней. */
record RiverStoneFrame(RiverStoneCandidate stone, double width) {
    Point point(double x, double y) {
        return new Point(RiverStoneWake.tenth(stone.x() + width * stone.radius() * x),
                RiverStoneWake.tenth(stone.y() + stone.radius() * y));
    }

    static RiverStoneLayer polygon(int rgb, float opacity, Point... points) {
        return layer(rgb, opacity, "MLZ", "M" + "L".repeat(points.length - 1) + "Z", points);
    }

    static RiverStoneLayer arc(Point... points) {
        return layer(0xe1fff9, .78f, "MQLZ", "MQLZ", points);
    }

    private static RiverStoneLayer layer(int rgb, float opacity, String kind, String commands, Point... points) {
        double[] coordinates = new double[points.length * 2];
        for (int i = 0; i < points.length; i++) {
            coordinates[i * 2] = points[i].x();
            coordinates[i * 2 + 1] = points[i].y();
        }
        return new RiverStoneLayer(rgb, opacity, kind, commands, false, coordinates);
    }

    record Point(double x, double y) {
    }
}
