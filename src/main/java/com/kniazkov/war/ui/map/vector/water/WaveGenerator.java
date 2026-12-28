package com.kniazkov.war.ui.map.vector.water;

import java.util.function.Consumer;
import java.util.function.DoubleBinaryOperator;

/** Исходные формулы короткой ветровой ряби и групп из семи бликов. */
final class WaveGenerator {
    private final ShoreNoise noise;
    private final DoubleBinaryOperator distance;
    private final Consumer<WaveMark> receiver;

    WaveGenerator(ShoreNoise noise, DoubleBinaryOperator distance, Consumer<WaveMark> receiver) {
        this.noise = noise;
        this.distance = distance;
        this.receiver = receiver;
    }

    void crest(double x, double y, WaveRandom random) {
        double depth = distance.applyAsDouble(x, y);
        if (depth < 3) {
            return;
        }
        double length = (1.2 + 9 * Math.pow(random.next(), 3)) * Math.min(1, depth / 10);
        double height = .24 + random.next() * .79;
        double tilt = noise.at(x / 41, y / 17) * length * .125;
        var band = random.next() < .47 ? WaveBand.DARK : WaveBand.LIGHT;
        receiver.accept(WaveMark.of(band, x, y, length, height, tilt));
        if (random.next() < .11) {
            receiver.accept(WaveMark.of(WaveBand.GLINT, x - .3, y - .53, length * .68, height, tilt * .7));
            receiver.accept(WaveMark.of(WaveBand.ECHO, x + length * .66, y + .69, length * .75,
                    height * .65, tilt * .77));
        }
    }

    void cluster(double cx, double cy, WaveRandom random) {
        if (distance.applyAsDouble(cx, cy) < 8) {
            return;
        }
        for (int j = 0; j < 7; j++) {
            double x = cx + random.next() * 14 - 7;
            double y = cy + random.next() * 6 - 3;
            double length = .45 + Math.pow(random.next(), 3) * 5;
            if (distance.applyAsDouble(x, y) > 3) {
                var band = j == 0 ? WaveBand.CLUSTER_HEAD : WaveBand.CLUSTER_TAIL;
                receiver.accept(WaveMark.of(band, x, y, length, .4 + random.next() * .6,
                        random.next() * .4 - .2));
            }
        }
    }
}
