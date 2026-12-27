package com.kniazkov.war.ui.map.vector.meadow;

import java.awt.geom.Path2D;

/** Неброские природные детали из макета: камень, сухая веточка и земляная кочка. */
final class NaturalDetails {
    private static final int[] STONES = {0xA2A187, 0xAAA383, 0x979879};

    private NaturalDetails() {
    }

    static MeadowDetail stone(MeadowRandom random) {
        var b = new DetailBuilder();
        b.shadow(3.5);
        b.fill(DetailBuilder.polygon(-3, 0, -2.3, -2.1, -0.4, -3, 1.6, -2.5, 3, -0.5, 1.4, 0.8,
                -1.7, 0.85), 0x73795C);
        b.fill(DetailBuilder.polygon(-3, 0, -2.3, -2.1, -0.4, -3, 1.6, -2.5, 2, -1, 0.2, -0.15),
                STONES[random.pick(STONES.length)]);
        b.fill(DetailBuilder.polygon(-2.8, -0.4, -2.3, -2.1, -0.4, -3, 1.6, -2.5, -0.8, -2), 0xD1C99D);
        return b.build();
    }

    static MeadowDetail twig() {
        var b = new DetailBuilder();
        var path = new Path2D.Double();
        path.moveTo(-5, 1.5);
        path.lineTo(-0.8, 0.5);
        path.lineTo(1.4, -1);
        path.lineTo(5.1, -0.9);
        path.moveTo(1, -1);
        path.lineTo(2.4, -3);
        path.moveTo(-0.6, 0.5);
        path.lineTo(-0.2, 1.5);
        path.lineTo(1.3, 1.7);
        b.shadow(path, 1.15, DetailBuilder.placement(0.45, 0.65, 1, 0));
        b.fill(DetailBuilder.stroke(path, 0.88), 0x85603A);
        var shine = new Path2D.Double();
        shine.moveTo(-4.9, 1.25);
        shine.lineTo(-0.85, 0.25);
        shine.lineTo(1.25, -1.24);
        shine.lineTo(4.7, -1.16);
        b.fill(DetailBuilder.stroke(shine, 0.37), 0xC39E61);
        return b.build();
    }

    static MeadowDetail mound() {
        var b = new DetailBuilder();
        b.shadow(3.9);
        b.fill(DetailBuilder.polygon(-3.7, 0, -2.6, -1.3, -1.6, -1.5, -0.7, -2.3, 1.7, -2, 3.7, 0.2,
                1, 1, -1, 0.4), 0x86643A);
        b.fill(DetailBuilder.polygon(-3.7, 0, -2.3, -1.6, -0.6, -2.35, 1, -2.1, 0.35, -1.1, -1.4, -0.3),
                0xB58A49);
        b.oval(0.2, -1.9, 0.9, 0.39, 0x674E31, 255);
        b.oval(-3, 1, 0.6, 0.38, 0x976E40, 255);
        b.oval(3.9, -0.65, 0.52, 0.38, 0x836737, 255);
        return b.build();
    }
}
