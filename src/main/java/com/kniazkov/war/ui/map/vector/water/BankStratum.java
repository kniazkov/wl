package com.kniazkov.war.ui.map.vector.water;

import static com.kniazkov.war.ui.map.vector.water.BankPolygon.point;

/** Одна обнажённая полоска земли с тремя связанными относительными полигонами. */
record BankStratum(int x, int y, double radius, int depth, double lean) {
    BankPolygon polygon(BankStratumBand band) {
        return switch (band) {
            case SHADOW -> BankPolygon.create(point(x, y), point(radius * 1.26, -.56), point(lean, depth * .78),
                    point(-radius * .85, -depth * .25), false);
            case LIGHT -> BankPolygon.create(point(x - .3, y), point(lean, depth * .65), point(-1.5, -depth * .43),
                    point(0, 0), true);
            case OCHRE -> BankPolygon.create(point(x - 2, y + depth * .5), point(3.6, -.65), point(-.3, 1.47),
                    point(-1.8, .3), false);
        };
    }

    ShorePlan footprint() {
        // Полный общий охват всей группы, включая AA каждого из трёх цветов.
        var dark = polygon(BankStratumBand.SHADOW).footprint();
        var light = polygon(BankStratumBand.LIGHT).footprint();
        var ochre = polygon(BankStratumBand.OCHRE).footprint();
        return new ShorePlan(Math.min(dark.left(), Math.min(light.left(), ochre.left())),
                Math.min(dark.top(), Math.min(light.top(), ochre.top())),
                Math.max(dark.right(), Math.max(light.right(), ochre.right())),
                Math.max(dark.bottom(), Math.max(light.bottom(), ochre.bottom())));
    }
}
