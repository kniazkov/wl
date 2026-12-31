package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.core.map.Cell;
import java.util.function.Consumer;
import java.util.function.DoubleBinaryOperator;

/** Кандидаты исходной осоки и рогоза до разрешения пересечений. */
final class SwampTuftCandidates {
    private final SwampField field;
    private final DoubleBinaryOperator shore;
    private final SwampNoise noise;
    private final int width;
    private final int height;
    private final boolean dry;

    SwampTuftCandidates(SwampField field, DoubleBinaryOperator shore, SwampNoise noise,
                        int width, int height, boolean dry) {
        this.field = field;
        this.shore = shore;
        this.noise = noise;
        this.width = width;
        this.height = height;
        this.dry = dry;
    }

    void cell(Cell owner, SwampRandom random, Consumer<SwampTuft> receiver) {
        var best = best(owner, random);
        if (best.score() < 0) {
            return;
        }
        double x = best.x();
        double y = best.y();
        accept(x, y, .78 + random.next() * .34, 2 + (int) (random.next() * 2.4),
                key(0, owner.x(), owner.y(), 0), receiver);
        for (int i = 0; i < 4; i++) {
            double a = x + random.next() * 18 - 9;
            double b = y + random.next() * 10 - 5;
            if (at(SwampMaterial.WET, a, b) > .28) {
                accept(a, b, .52 + random.next() * .38, i == 0 ? 2 : 0,
                        key(1, owner.x(), owner.y(), i), receiver);
            }
        }
        for (int i = 0; i < 13; i++) {
            scattered(owner, random, i, receiver);
        }
    }

    private Choice best(Cell owner, SwampRandom random) {
        var best = new Choice(0, 0, -10);
        for (int i = 0; i < 30; i++) {
            double x = owner.x() * 36 + 6 + random.next() * 24;
            double y = owner.y() * 36 + 11 + random.next() * 21;
            if (inside(x, y) && shore.applyAsDouble(x, y) <= -.6) {
                double score = at(SwampMaterial.WET, x, y)
                        - .9 * Math.abs(.28 - at(SwampMaterial.POOLS, x, y)) + random.next() * .36;
                if (score > best.score()) {
                    best = new Choice(x, y, score);
                }
            }
        }
        return best;
    }

    private void scattered(Cell owner, SwampRandom random, int trial, Consumer<SwampTuft> receiver) {
        double x = owner.x() * 36 + random.next() * 39 - 2;
        double y = owner.y() * 36 + random.next() * 38 - 1;
        double pools = at(SwampMaterial.POOLS, x, y);
        if (at(SwampMaterial.WET, x, y) < .2 || pools > .45) {
            return;
        }
        boolean tall = random.next() < (pools > .07 ? .31 : .13);
        accept(x, y, tall ? .65 + random.next() * .32 : .34 + random.next() * .4,
                tall ? 1 + (int) (random.next() * 2) : 0, key(2, owner.x(), owner.y(), trial), receiver);
    }

    void edge(int x, int y, SwampRandom random, Consumer<SwampTuft> receiver) {
        if (at(SwampMaterial.WET, x, y) < .1 || noise.at(x / 16.0, y / 10.0) < -.18) {
            return;
        }
        double distance = shore.applyAsDouble(x, y);
        if (distance >= -2.9 && distance <= .55 && random.next() <= .32) {
            accept(x, y, .45 + .49 * random.next(), random.next() < .26 ? 2 : 0,
                    key(3, x, y, 0), receiver);
        }
    }

    private void accept(double x, double y, double scale, int heads, long priority,
                        Consumer<SwampTuft> receiver) {
        if (inside(x, y) && shore.applyAsDouble(x, y) <= (dry ? -Double.MIN_VALUE : .6)
                && (!dry || at(SwampMaterial.WET, x, y) > 0)) {
            receiver.accept(new SwampTuft(x, y, scale, heads, priority));
        }
    }

    private boolean inside(double x, double y) {
        return x > 1 && x < width - 1 && y > 2 && y < height - 1;
    }

    private float at(SwampMaterial material, double x, double y) {
        return field.at(material, Math.toIntExact(Math.round(x)), Math.toIntExact(Math.round(y)));
    }

    static long key(int group, int x, int y, int trial) {
        // Все координаты мира меньше 16384; группы важнее позиции.
        return ((long) group << 32) | ((long) y << 18) | ((long) x << 4) | trial;
    }

    static SwampRandom random(long fingerprint, long key, long phase) {
        long seed = fingerprint ^ phase ^ key * 0x9e3779b97f4a7c15L;
        return new SwampRandom((int) (seed ^ (seed >>> 32)));
    }

    private record Choice(double x, double y, double score) {
    }
}
