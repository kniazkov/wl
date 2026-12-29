package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.WaveBand;
import com.kniazkov.war.ui.map.vector.water.WaveMark;
import com.kniazkov.war.ui.map.vector.water.WaveRandom;
import java.util.function.Consumer;
import java.util.function.DoubleBinaryOperator;

/** Исходная ветровая рябь и группы бликов, адаптированные к канонической оси русла. */
final class RiverWaveGenerator {
    private final DoubleBinaryOperator noise;
    private final Source source;
    private final Consumer<RiverWaveMark> receiver;
    private final boolean original;

    RiverWaveGenerator(DoubleBinaryOperator noise, Source source, Consumer<RiverWaveMark> receiver,
                       boolean original) {
        this.noise = noise;
        this.source = source;
        this.receiver = receiver;
        this.original = original;
    }

    void crest(double x, double y, WaveRandom random) {
        var sample = source.at(x, y);
        // Pinned river.html начинает рябь с 2. Для прежнего моря сохраняем
        // принятый порог 3; режим эталона всегда использует оригинальный 2.
        if (sample.distance() < (original || sample.oriented() ? 2 : 3)) {
            return;
        }
        double length = (1.2 + 9 * Math.pow(random.next(), 3)) * Math.min(1, sample.distance() / 10);
        double height = .24 + random.next() * .79;
        double tilt = noise.applyAsDouble(x / 41, y / 17) * length * .125;
        var axis = RiverWaveAxis.of(x, y, sample, original);
        var band = random.next() < .47 ? WaveBand.DARK : WaveBand.LIGHT;
        emit(WaveMark.of(band, x, y, length, height, tilt), axis);
        if (random.next() < .11) {
            emit(WaveMark.of(WaveBand.GLINT, x - .3, y - .53, length * .68, height, tilt * .7), axis);
            emit(WaveMark.of(WaveBand.ECHO, x + length * .66, y + .69, length * .75,
                    height * .65, tilt * .77), axis);
        }
    }

    void cluster(double cx, double cy, WaveRandom random) {
        var center = source.at(cx, cy);
        if (center.distance() < 8 || center.inland() > .4) {
            return;
        }
        // Макет оставляет группы открытой воде, где направление ветра
        // не зависит от оси; дочерние блики не переходят на клетки RIVER.
        var axis = new RiverWaveAxis(0, 0, 1, 0, false);
        for (int j = 0; j < 7; j++) {
            double x = cx + random.next() * 14 - 7;
            double y = cy + random.next() * 6 - 3;
            double length = .45 + Math.pow(random.next(), 3) * 5;
            if (source.at(x, y).distance() > 3) {
                var band = j == 0 ? WaveBand.CLUSTER_HEAD : WaveBand.CLUSTER_TAIL;
                emit(WaveMark.of(band, x, y, length, .4 + random.next() * .6, random.next() * .4 - .2), axis);
            }
        }
    }

    private void emit(WaveMark mark, RiverWaveAxis axis) {
        receiver.accept(RiverWaveMark.of(mark, axis));
    }

    @FunctionalInterface
    interface Source {
        RiverWavePoint at(double x, double y);
    }
}
