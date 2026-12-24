package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Terrain;

/** Строит изогнутые хребты переменной ширины из перекрывающихся площадок 2 × 2. */
final class Ridges {
    // От центра любой клетки до ближайшего узла сетки не больше √2 / 2.
    private static final double TIP_RADIUS = 0.72;

    private final Field field;
    private final int[] offsets;
    private final boolean[] slopes;
    private final int minimum;
    private final int target;
    private int peaks;
    private int area;

    Ridges(Field field, TerrainBudget budget) {
        this.field = field;
        minimum = budget.highlands() - budget.hills();
        // Часть будущего подножия займут перевалы и русла. Считаем только доступную сушу.
        int riverReserve = Math.min(budget.rivers() / 4, budget.highlands() / 12);
        target = budget.highlands() + budget.highlands() / 16 + riverReserve;
        slopes = new boolean[field.tiles.length];
        offsets = new int[] {0, 1, field.stride, field.stride + 1};
    }

    int grow(int length) {
        for (int origin : field.shuffled(Terrain.PLAIN)) {
            if (enough()) {
                break;
            }
            if (room(origin)) {
                ridge(origin, length);
            }
        }
        return peaks;
    }

    private boolean room(int origin) {
        if (field.tiles[origin] != Terrain.PLAIN) {
            return false;
        }
        for (int step : field.neighbors) {
            if (field.tiles[origin + step] != Terrain.PLAIN) {
                return false;
            }
        }
        return true;
    }

    private boolean enough() {
        return peaks >= minimum && area >= target;
    }

    private void ridge(int origin, int length) {
        double heading = field.random.nextDouble(2 * Math.PI);
        int span = Math.max(6, length * field.random.nextInt(8, 15) / 10);
        arm(origin, heading, span / 2);
        arm(origin, heading + Math.PI, span - span / 2);
        if (span >= 12 && !enough() && field.random.nextInt(3) != 0) {
            double side = field.random.nextBoolean() ? 1 : -1;
            double spur = heading + side * field.random.nextDouble(0.85, 1.6);
            arm(origin, spur, field.random.nextInt(4, span / 2));
        }
    }

    private void arm(int origin, double heading, int length) {
        double x = origin % field.stride;
        double y = origin / field.stride;
        double angle = heading;
        double radius = field.random.nextDouble(1.0, 2.0);
        for (int i = 0; i < length && !enough(); i++) {
            int center = (int) Math.round(y) * field.stride + (int) Math.round(x);
            if (!fits(center)) {
                break;
            }
            double taper = Math.min(1.0, (length - i) / 4.0);
            raise(x, y, Math.max(TIP_RADIUS, radius * taper));
            angle += field.random.nextDouble(-0.48, 0.48);
            if (i % 3 == 2) {
                radius = field.random.nextDouble(0.65, 2.0);
            }
            x += StrictMath.cos(angle);
            y += StrictMath.sin(angle);
        }
    }

    private void raise(double x, double y, double radius) {
        int left = Math.max(1, (int) Math.floor(x - radius));
        int top = Math.max(1, (int) Math.floor(y - radius));
        for (int row = top; row < field.size && row <= y + radius; row++) {
            for (int col = left; col < field.size && col <= x + radius; col++) {
                double dx = x - col;
                double dy = y - row;
                int tile = row * field.stride + col;
                if (dx * dx + dy * dy <= radius * radius && fits(tile)) {
                    lift(tile);
                }
            }
        }
    }

    private boolean fits(int tile) {
        for (int offset : offsets) {
            Terrain type = field.tiles[tile + offset];
            if (type != Terrain.PLAIN && type != Terrain.MOUNTAINS) {
                return false;
            }
        }
        return true;
    }

    // Даже на конце отрога и у берега поднимаем площадку целиком.
    private void lift(int tile) {
        for (int offset : offsets) {
            if (field.tiles[tile + offset] == Terrain.PLAIN) {
                include(tile + offset);
                for (int step : field.neighbors) {
                    include(tile + offset + step);
                }
                field.tiles[tile + offset] = Terrain.MOUNTAINS;
                peaks++;
            }
        }
    }

    private void include(int tile) {
        if (!slopes[tile] && field.tiles[tile] == Terrain.PLAIN) {
            slopes[tile] = true;
            area++;
        }
    }
}
