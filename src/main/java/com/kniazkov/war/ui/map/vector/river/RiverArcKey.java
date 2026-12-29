package com.kniazkov.war.ui.map.vector.river;

/** Битовое представление мировой вершины: сначала y, потом x. */
final class RiverArcKey {
    private RiverArcKey() {
    }

    static long of(float x, float y) {
        return (long) Float.floatToIntBits(y) << 32 | Integer.toUnsignedLong(Float.floatToIntBits(x));
    }

    static double distance(long a, long b) {
        double dx = (double) Float.intBitsToFloat((int) a) - Float.intBitsToFloat((int) b);
        double dy = (double) Float.intBitsToFloat((int) (a >>> 32)) - Float.intBitsToFloat((int) (b >>> 32));
        return Math.hypot(dx, dy);
    }
}
