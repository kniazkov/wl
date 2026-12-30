package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.WaveRandom;
import java.util.function.Consumer;

/** Первый x-major цикл обнажённой земли из river.html. */
final class RiverBankStrata {
    private final RiverBankSamples samples;

    RiverBankStrata(RiverBankSamples samples) {
        this.samples = samples;
    }

    void trial(int x, int y, WaveRandom random, Consumer<RiverBankMark> receiver) {
        // Чистый ранний фильтр не расходует RNG и не создаёт материал вне подходящих холмов.
        if (samples.hill(x, y) < .32 || samples.distance(x, y + 1) < samples.distance(x, y - 1)) {
            return;
        }
        float bank = samples.bank(x, y);
        if (bank < .12 || bank > .27 || random.next() > .56) {
            return;
        }
        double r = .6 + random.next() * 1.6;
        int z = depth(x, y);
        if (z < 1) {
            return;
        }
        double lean = 1.65 * samples.noise((x + 4) * .17, (y + 4) * .23);
        receiver.accept(new RiverBankMark(RiverBankBand.SHADOW, false,
                x, y, r * 1.26, -.56, lean, z * .78, -r * .85, -z * .25));
        receiver.accept(new RiverBankMark(RiverBankBand.LIGHT, false,
                x - .3, y, lean, z * .65, -1.5, -z * .43));
        receiver.accept(new RiverBankMark(RiverBankBand.OCHRE, false,
                x - 2, y + z * .5, 3.6, -.65, -.3, 1.47, -1.8, .3));
    }

    private int depth(int x, int y) {
        int z = 0;
        while (z < 9 && samples.distance(x, y + z + 1) < -1 && samples.bank(x, y + z + 1) > .14) {
            z++;
        }
        return z;
    }
}
