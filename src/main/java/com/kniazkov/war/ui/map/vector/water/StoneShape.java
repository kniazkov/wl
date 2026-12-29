package com.kniazkov.war.ui.map.vector.water;

import java.util.ArrayList;
import java.util.List;

/** Полный камень: тень, три фасетки и (мокрый берег) светлая дуга в исходном порядке. */
record StoneShape(StoneCandidate candidate, List<StoneFace> faces) {
    static StoneShape of(StoneCandidate stone, WaveRandom random) {
        var frame = new Frame(stone, .72 + random.next() * .71);
        var top = frame.point(-.47 + random.next() * .6, -.38 - random.next() * .79);
        var a = frame.point(-1, -.05);
        var b = frame.point(.19, .17);
        var c = frame.point(.91, -.09);
        var faces = new ArrayList<StoneFace>(5);
        faces.add(StoneFace.polygon(stone.distance() < 0 ? 0x392f1f : 0x0b444e, .57f,
                frame.point(-1.12, .04), frame.point(0, -.5), frame.point(1.49, .12),
                frame.point(.79, .56), frame.point(-.6, .49)));
        faces.add(StoneFace.polygon(0x494f4e, 1, a, top, frame.point(.55, -.57), c,
                b, frame.point(-.58, .18)));
        faces.add(StoneFace.polygon(0x85857a, 1, a, top, frame.point(.32, -.45), b));
        faces.add(StoneFace.polygon(0xc9c6b2, 1, a, top, frame.point(-.4, -.26)));
        if (stone.distance() > 0) {
            faces.add(StoneFace.arc(frame.point(-1.2, .13), frame.point(-.77, .69),
                    frame.point(.45, .36), frame.point(-.54, .27)));
        }
        return new StoneShape(stone, List.copyOf(faces));
    }

    ShorePlan footprint() {
        int left = Integer.MAX_VALUE;
        int top = Integer.MAX_VALUE;
        int right = Integer.MIN_VALUE;
        int bottom = Integer.MIN_VALUE;
        for (var face : faces) {
            for (var p : face.points()) {
                left = Math.min(left, p.x());
                right = Math.max(right, p.x());
                top = Math.min(top, p.y());
                bottom = Math.max(bottom, p.y());
            }
        }
        return new ShorePlan(WaveFootprint.lower(left, left, left, left),
                WaveFootprint.lower(top, top, top, top),
                WaveFootprint.upper(right, right, right, right) + 1,
                WaveFootprint.upper(bottom, bottom, bottom, bottom) + 1);
    }

    private record Frame(StoneCandidate stone, double width) {
        BankPolygon.Point point(double x, double y) {
            return BankPolygon.point(stone.x() + width * stone.radius() * x,
                    stone.y() + stone.radius() * y);
        }
    }
}
