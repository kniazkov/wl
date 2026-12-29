package com.kniazkov.war.ui.map.vector.water;

import java.util.function.Consumer;
import static com.kniazkov.war.ui.map.vector.water.BankPolygon.point;

/** Вторая исходная последовательность испытаний пены, гальки, полосок и тростника. */
final class MicroDetailGenerator {
    private final MicroDetailSamples samples;
    private final ShoreNoise noise;
    private final Consumer<MicroDetailMark> receiver;
    private final Consumer<StoneCandidate> stones;

    MicroDetailGenerator(MicroDetailSamples samples, ShoreNoise noise, Consumer<MicroDetailMark> receiver) {
        this(samples, noise, receiver, stone -> { });
    }

    MicroDetailGenerator(MicroDetailSamples samples, ShoreNoise noise, Consumer<MicroDetailMark> receiver,
                         Consumer<StoneCandidate> stones) {
        this.samples = samples;
        this.noise = noise;
        this.receiver = receiver;
        this.stones = stones;
    }

    // Один общий поток испытаний: прежние краски и принятый кандидат камня.
    boolean trial(int x, int y, WaveRandom random) {
        double distance = samples.distance().at(x, y);
        if (distance < -14 || distance > 26) {
            return false;
        }
        var p = MicroDetailPoint.at(samples, x, y, distance, random);
        if (distance > 0) {
            wet(p, random);
        }
        grit(p, random);
        reeds(p, random);
        return stoneTrial(p, random);
    }

    private void wet(MicroDetailPoint p, WaveRandom random) {
        foam(p, random);
        if (p.distance() > 2 && p.distance() < 20
                && random.next() < .052 * (.4 + p.hill() + p.wood() + p.stone())) {
            double size = .8 + Math.pow(random.next(), 2) * 3;
            receiver.accept(MicroDetailMark.polygon(MicroDetailBand.WET_ROCK, point(p.u() - size, p.v()),
                    point(size * .68, -size * .42), point(size * .97, size * .13),
                    point(.37 * size, .47 * size), point(-1.37 * size, .3 * size)));
        }
        if (p.distance() < 10 && p.wood() > .23 && random.next() < .16 * p.wood()) {
            receiver.accept(MicroDetailMark.dash(point(p.u(), p.v()), 1 + random.next() * 6,
                    .82, random.next() * .3));
        }
    }

    private void foam(MicroDetailPoint p, WaveRandom random) {
        double wave = 4.3 + 2 * noise.at(p.guardX() / 15, p.guardY() / 17)
                + 1.8 * noise.at(p.guardX() / 50, p.guardY() / 48);
        if (p.distance() < 1.8 + random.next() * 1.2 && random.next() < .5
                || Math.abs(p.distance() - wave) < .64
                && noise.at(p.guardX() / 24 + 37, p.guardY() / 16) > .12 && random.next() < .43) {
            double length = .6 + random.next() * 2.8;
            var band = p.distance() < 3 ? MicroDetailBand.FOAM_NEAR : MicroDetailBand.FOAM_OUTER;
            receiver.accept(MicroDetailMark.triangle(band, point(p.u(), p.v()),
                    point(p.tx() * length, p.ty() * length),
                    point(-p.tx() * length * .6 + p.ty() * .54, -p.ty() * length * .6 - p.tx() * .54)));
        }
    }

    private void grit(MicroDetailPoint p, WaveRandom random) {
        if (p.distance() < 0 && samples.bank().at(p.x(), p.y()) > .04 && random.next() < .30) {
            double r = .22 + random.next() * .62;
            var band = random.next() < .48 ? MicroDetailBand.GRIT_DARK : MicroDetailBand.GRIT_LIGHT;
            receiver.accept(MicroDetailMark.triangle(band, point(p.u(), p.v()), point(r, -r * .53),
                    point(r * .6, r * .67)));
        }
    }

    private void reeds(MicroDetailPoint p, WaveRandom random) {
        if (p.distance() < -.6 && p.distance() > -9
                && (samples.bank().at(p.x(), p.y()) < .48 || p.wood() > .52)
                && random.next() < .11 * (p.wood() + .3)) {
            for (int z = 0; z < 4; z++) {
                double dx = random.next() * 2.9 - 1.4;
                double size = (1.5 + random.next() * 3.8) * (.6 + p.wood());
                var band = z % 2 == 0 ? MicroDetailBand.REED_DARK : MicroDetailBand.REED_LIGHT;
                receiver.accept(MicroDetailMark.triangle(band, point(p.u() + dx, p.v()),
                        point(dx * .83, -size), point(.53 - dx * .83, size)));
            }
        }
    }

    private boolean stoneTrial(MicroDetailPoint p, WaveRandom random) {
        double d = p.distance();
        if (d > -5 && d < 18 && random.next() < (d < 2 ? .026 : .004)
                * (.12 + 2.18 * p.stone() + 1.45 * p.hill() + .32 * p.wood())
                * (d < 10 ? 1 : p.stone())
                * Math.clamp(.7 + 1.45 * noise.at(p.guardX() / 14, p.guardY() / 13), .08, 1.5)) {
            double radius = (.39 + Math.pow(random.next(), 2.6)
                    * (1.2 + 3.6 * p.stone() + p.hill())) * (d > 8 ? .76 : 1);
            stones.accept(new StoneCandidate(p.x(), p.y(), p.u(), p.v(), radius, d));
            return true;
        }
        return false;
    }
}
