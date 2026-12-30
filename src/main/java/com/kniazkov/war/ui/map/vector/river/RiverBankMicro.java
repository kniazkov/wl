package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.WaveRandom;
import java.util.function.Consumer;

/** Второй y-major цикл речной пены, мелких пятен и травы; камни не рисует. */
final class RiverBankMicro {
    private final RiverBankSamples samples;
    private final Consumer<RiverStoneCandidate> stones;

    RiverBankMicro(RiverBankSamples samples) {
        this(samples, stone -> { });
    }

    RiverBankMicro(RiverBankSamples samples, Consumer<RiverStoneCandidate> stones) {
        this.samples = samples;
        this.stones = stones;
    }

    boolean trial(int x, int y, WaveRandom random, Consumer<RiverBankMark> receiver) {
        double d = samples.distance(x, y);
        if (d < -14 || d > 26) {
            return false;
        }
        var p = RiverBankPoint.at(samples, x, y, d, random);
        if (d > 0) {
            wet(p, random, receiver);
        }
        grit(p, random, receiver);
        reeds(p, random, receiver);
        return stoneBoundary(p, random);
    }

    private void wet(RiverBankPoint p, WaveRandom random, Consumer<RiverBankMark> receiver) {
        foam(p, random, receiver);
        if (p.distance() > 2 && p.distance() < 20
                && random.next() < .043 * (.4 + p.hill() + p.wood() + p.stone())) {
            double size = .8 + Math.pow(random.next(), 2) * 3;
            receiver.accept(new RiverBankMark(RiverBankBand.WET_ROCK, false, p.u() - size, p.v(),
                    size * .68, -size * .42, size * .97, size * .13, .37 * size, .47 * size,
                    -1.37 * size, .3 * size));
        }
        if (p.distance() < 10 && p.wood() > .23 && random.next() < .16 * p.wood()) {
            double length = 1 + random.next() * 6;
            double slope = random.next() * .3;
            receiver.accept(new RiverBankMark(RiverBankBand.WET_STREAK, true, p.u(), p.v(),
                    length * .48, -.82 + slope * .55, length, slope,
                    -length * .63, .82 * .45 - slope * .6));
        }
    }

    private void foam(RiverBankPoint p, WaveRandom random, Consumer<RiverBankMark> receiver) {
        double wave = 4.3 + 2 * samples.noise(p.guardX() / 15, p.guardY() / 17)
                + 1.8 * samples.noise(p.guardX() / 50, p.guardY() / 48);
        if ((p.inland() < .5 || random.next() < p.stone() * .22 + .05)
                && (p.distance() < 1.8 + random.next() * 1.2 && random.next() < .5
                || Math.abs(p.distance() - wave) < .64 && samples.noise(p.guardX() / 24 + 37,
                p.guardY() / 16) > .12 && random.next() < .43)) {
            double length = .6 + random.next() * 2.8;
            var band = p.distance() < 3 ? RiverBankBand.FOAM_NEAR : RiverBankBand.FOAM_OUTER;
            receiver.accept(new RiverBankMark(band, false, p.u(), p.v(), p.tx() * length, p.ty() * length,
                    -p.tx() * length * .6 + p.ty() * .54, -p.ty() * length * .6 - p.tx() * .54));
        }
    }

    private void grit(RiverBankPoint p, WaveRandom random, Consumer<RiverBankMark> receiver) {
        if (p.distance() < 0 && samples.bank(p.x(), p.y()) > .04 && random.next() < .30) {
            double r = .22 + random.next() * .62;
            var band = random.next() < .48 ? RiverBankBand.GRIT_DARK : RiverBankBand.GRIT_LIGHT;
            receiver.accept(new RiverBankMark(band, false, p.u(), p.v(), r, -r * .53, r * .6, r * .67));
        }
    }

    private void reeds(RiverBankPoint p, WaveRandom random, Consumer<RiverBankMark> receiver) {
        double probability = .11 * (p.wood() + .3 + p.inland() * (1 - p.stone()) * .48)
                * (1 - p.inland() * Math.clamp(.45 - 1.48 * samples.noise(p.guardX() / 15 - 5,
                p.guardY() / 19), 0, 1));
        if (p.distance() < -.55 && p.distance() > -8
                && (samples.bank(p.x(), p.y()) < .48 || p.wood() > .52) && random.next() < probability) {
            for (int z = 0; z < 4; z++) {
                double dx = random.next() * 2.9 - 1.4;
                double size = (1.5 + random.next() * 3.8) * (.6 + p.wood()) * (.98 - .25 * p.inland());
                var band = z % 2 == 0 ? RiverBankBand.REED_DARK : RiverBankBand.REED_LIGHT;
                receiver.accept(new RiverBankMark(band, false, p.u() + dx, p.v(),
                        dx * .83, -size, .53 - dx * .83, size));
            }
        }
    }

    private boolean stoneBoundary(RiverBankPoint p, WaveRandom random) {
        double d = p.distance();
        if (d > -4.2 && d < 18 && random.next() < (d < 2 ? .026 : p.inland() > .5 ? .0012 : .004)
                * (.15 + 2.02 * p.stone() + 1.95 * p.hill() + .38 * p.wood()) * (d < 10 ? 1 : p.stone())
                * Math.clamp(.7 + 1.45 * samples.noise(p.guardX() / 14, p.guardY() / 13), .08, 1.5)) {
            // Ровно прежнее последнее случайное число #335; выбор грани
            // происходит лишь после сортировки всей последовательности.
            double radius = (.39 + Math.pow(random.next(), 2.6) * (1.2 + 3.6 * p.stone() + p.hill()))
                    * (d > 8 ? .76 : 1);
            stones.accept(new RiverStoneCandidate(p.x(), p.y(), p.u(), p.v(), radius, d));
            return true;
        }
        return false;
    }
}
