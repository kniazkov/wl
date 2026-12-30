package com.kniazkov.war.ui.map.vector.swamp;

import java.util.ArrayList;
import java.util.List;

/** Депрессии одного владельца SWAMP сохраняют порядок исходной генерации. */
record SwampPatch(int column, int row, List<SwampDepression> depressions) {
    static SwampPatch generate(int column, int row, SwampRandom random) {
        double cx = 22 + column * 36 + random.next() * 18 - 9;
        double cy = 22 + row * 36 + random.next() * 17 - 8;
        boolean thin = random.next() < .32;
        double width = thin ? 5.3 + random.next() * 3.9 : 8 + random.next() * 5.8;
        double height = thin ? 1.5 + random.next() * .83 : 1.83 + random.next() * 2.33;
        var result = new ArrayList<SwampDepression>(4);
        result.add(new SwampDepression(cx, cy, width, height, random.next() * .37 - .185));
        int side = random.next() < .5 ? -1 : 1;
        for (int i = 0; i < (thin ? 1 : 3); i++) {
            result.add(new SwampDepression(cx + side * (random.next() * 1.5 - .35) * width,
                    cy + random.next() * 10 - 5, 3 + random.next() * 5, 1.1 + random.next() * 1.65,
                    .39 * random.next() - .19));
        }
        return new SwampPatch(column, row, List.copyOf(result));
    }

    double strength(int x, int y) {
        int dx = Math.abs(x - 22 - 36 * column);
        int dy = Math.abs(y - 22 - 36 * row);
        return dx < 49 && dy < 49 ? Math.exp(-(dx * dx + dy * dy) / 368.0) : 0;
    }

    double pool(double x, double y) {
        double result = -1;
        for (var depression : depressions) {
            result = Math.max(result, depression.value(x, y));
        }
        return result;
    }
}
