package com.kniazkov.war.ui.map.vector.meadow;

import java.awt.Shape;
import java.awt.geom.Path2D;

/** Зелёные растительные образцы; силуэты и локальные пропорции утверждённого renderMeadow. */
final class PlantDetails {
    private static final int[] LEAVES = {0x39763C, 0x468335, 0x33713B, 0x518935};
    private static final int[] LIGHT = {0xAED357, 0x94C658, 0x82B14E};
    private static final int[] SPRIGS = {0x89B853, 0x73AC4F, 0x569546, 0x599E57};

    private PlantDetails() {
    }

    static MeadowDetail leaves(MeadowRandom random, boolean wide) {
        var b = new DetailBuilder();
        leaves(b, random, 3 + random.pick(4), wide);
        return b.build();
    }

    private static void leaves(DetailBuilder b, MeadowRandom random, int count, boolean wide) {
        b.shadow(wide ? 3.9 : 2.9);
        var blade = blade(wide);
        var shine = leafShine(wide);
        for (int i = 0; i < count; i++) {
            double angle = -70 + (i + random.between(0.08, 0.92)) * 140 / count;
            var transform = DetailBuilder.placement(0, 0, random.between(0.58, 1.17), angle);
            b.fill(blade, LEAVES[random.pick(LEAVES.length)], 255, transform);
            b.fill(shine, LIGHT[random.pick(LIGHT.length)], 224, transform);
        }
    }

    private static Shape blade(boolean wide) {
        var path = new Path2D.Double();
        path.moveTo(0, 0);
        if (wide) {
            path.quadTo(-2.2, -1.7, 0, -4);
            path.quadTo(1.9, -2.6, 0, 0);
        } else {
            path.quadTo(-1, -2, 0.6, -5);
            path.quadTo(0.25, -3, 0.42, -0.4);
        }
        path.closePath();
        return path;
    }

    private static Shape leafShine(boolean wide) {
        var path = new Path2D.Double();
        if (wide) {
            path.moveTo(-0.1, -0.4);
            path.quadTo(-1.65, -2.1, 0, -3.9);
        } else {
            path.moveTo(-0.3, -1);
            path.quadTo(-0.6, -2, 0.6, -5);
            path.lineTo(-0.15, -1);
        }
        path.closePath();
        return path;
    }

    static MeadowDetail sprig(MeadowRandom random) {
        var b = new DetailBuilder();
        b.shadow(1.8);
        var leaves = new Path2D.Double();
        leaves.moveTo(0, 0.22);
        leaves.quadTo(-2.3, 0.18, -2.55, -1.86);
        leaves.quadTo(-0.81, -1.88, 0, -0.28);
        leaves.quadTo(0.37, -2.35, 2.42, -2.38);
        leaves.quadTo(2.1, -0.1, 0, 0.22);
        leaves.closePath();
        b.fill(leaves, 0x3E7639);
        var light = new Path2D.Double();
        light.moveTo(0, 0);
        light.quadTo(-1.55, -2.3, -0.4, -3.68);
        light.quadTo(0.99, -2.22, 0, 0);
        light.moveTo(0.12, -0.12);
        light.quadTo(0.35, -2.33, 2.42, -2.38);
        light.closePath();
        b.fill(light, SPRIGS[random.pick(SPRIGS.length)]);
        var shine = new Path2D.Double();
        shine.moveTo(-0.25, -0.2);
        shine.lineTo(-2.55, -1.86);
        shine.quadTo(-1.06, -2.01, -0.25, -0.2);
        shine.closePath();
        b.fill(shine, 0x93BD58, 217);
        return b.build();
    }

    static MeadowDetail stalks(MeadowRandom random) {
        var b = new DetailBuilder();
        // Листья уже содержат тень: стебли не добавляют ещё одну тень.
        leaves(b, random, 5, false);
        var stem = new Path2D.Double();
        stem.moveTo(0, 0);
        stem.quadTo(-1, -3, 0.6, -6.2);
        var outlined = DetailBuilder.stroke(stem, 0.46);
        var flower = DetailBuilder.polygon(0.15, -4.2, -0.32, -6.3, 1.36, -8.2, 1.2, -5.9);
        var shine = DetailBuilder.polygon(0.15, -4.2, -0.32, -6.3, 1.36, -8.2);
        for (int angle : new int[] {-31, 1, 32}) {
            var transform = DetailBuilder.placement(0, -0.2, random.between(0.7, 1.22),
                    angle + random.between(-7, 7));
            b.fill(outlined, 0x50813A, 255, transform);
            b.fill(flower, 0x82B548, 255, transform);
            b.fill(shine, 0xA0C861, 255, transform);
        }
        return b.build();
    }

    static MeadowDetail clover() {
        var b = new DetailBuilder();
        b.shadow(2.4);
        var leaf = new Path2D.Double();
        leaf.moveTo(0, 0);
        leaf.curveTo(-3.3, -2.4, -0.8, -3.8, 0, -2.6);
        leaf.curveTo(1.5, -3.8, 2.2, -1.5, 0, 0);
        var stripe = DetailBuilder.polygon(-1.1, -1.5, 0, -2, 1, -1.55, 0, -1.4);
        for (int i = 0; i < 3; i++) {
            var transform = DetailBuilder.placement(0, 0, 1, 120 * i);
            b.fill(leaf, 0x38804A, 255, transform);
            b.fill(stripe, 0x84B963, 255, transform);
        }
        return b.build();
    }
}
