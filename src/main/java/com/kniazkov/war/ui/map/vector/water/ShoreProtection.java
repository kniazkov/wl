package com.kniazkov.war.ui.map.vector.water;

/** Узкие локальные ограничения, не позволяющие шуму уничтожить настоящие связи клеток. */
final class ShoreProtection {
    private static final int RADIUS = 4;
    private static final int MOUTH_DEPTH = 6;
    private final ShoreCells cells;

    ShoreProtection(ShoreCells cells) {
        this.cells = cells;
    }

    double distance(int x, int y, double original) {
        int col = Math.floorDiv(x, ShoreCells.CELL);
        int row = Math.floorDiv(y, ShoreCells.CELL);
        int dx = Math.floorMod(x, ShoreCells.CELL) - ShoreCells.HALF;
        int dy = Math.floorMod(y, ShoreCells.CELL) - ShoreCells.HALF;
        int sign = cells.sign(col, row);
        if (diagonal(col, row, dx, dy)) {
            // В шахматном контакте четыре сектора сходятся в точке, а не в сухом мосту.
            if (dx == -ShoreCells.HALF || dy == -ShoreCells.HALF) {
                return 0;
            }
            return force(original, sign);
        }
        if (mouth(col, row, dx, dy, sign)) {
            return force(original, 1);
        }
        return corridor(col, row, dx, dy, sign) ? force(original, sign) : original;
    }

    private boolean corridor(int col, int row, int dx, int dy, int sign) {
        return Math.abs(dx) <= RADIUS && Math.abs(dy) <= RADIUS
                || Math.abs(dy) <= RADIUS && cells.sign(col + Integer.signum(dx), row) == sign
                || Math.abs(dx) <= RADIUS && cells.sign(col, row + Integer.signum(dy)) == sign;
    }

    private boolean mouth(int col, int row, int dx, int dy, int sign) {
        if (sign == 1) {
            return Math.abs(dy) <= RADIUS && cells.river(col + Integer.signum(dx), row)
                    || Math.abs(dx) <= RADIUS && cells.river(col, row + Integer.signum(dy));
        }
        return cells.river(col, row) && (Math.abs(dy) <= RADIUS && nearMouth(col, row, dx, 0)
                || Math.abs(dx) <= RADIUS && nearMouth(col, row, 0, dy));
    }

    private boolean nearMouth(int col, int row, int dx, int dy) {
        return Math.max(Math.abs(dx), Math.abs(dy)) >= ShoreCells.HALF - MOUTH_DEPTH
                && cells.sign(col + Integer.signum(dx), row + Integer.signum(dy)) == 1;
    }

    private boolean diagonal(int col, int row, int dx, int dy) {
        if (Math.abs(dx) < ShoreCells.HALF - RADIUS || Math.abs(dy) < ShoreCells.HALF - RADIUS) {
            return false;
        }
        int vertexX = col + (dx > 0 ? 1 : 0);
        int vertexY = row + (dy > 0 ? 1 : 0);
        if (vertexX <= 0 || vertexX >= cells.columns() || vertexY <= 0 || vertexY >= cells.rows()) {
            return false;
        }
        int nw = cells.sign(vertexX - 1, vertexY - 1);
        int ne = cells.sign(vertexX, vertexY - 1);
        return nw != ne && cells.sign(vertexX - 1, vertexY) == ne && cells.sign(vertexX, vertexY) == nw;
    }

    private static double force(double value, int sign) {
        return sign * Math.max(1, sign * value);
    }
}
