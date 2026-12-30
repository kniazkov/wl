package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.core.map.Cell;
import java.util.function.Consumer;

/** Читает принятое поле, а не создаёт новые водоёмы или расстановку местности. */
final class SwampMicroGenerator {
    static final int TRIALS = 210;
    private final SwampField field;

    SwampMicroGenerator(SwampField field) {
        this.field = field;
    }

    void cell(Cell owner, SwampRandom random, Consumer<SwampMicroMark> receiver) {
        SwampNeighborhood.checkpoint();
        for (int t = 0; t < TRIALS; t++) {
            trial(owner, t, random, receiver);
        }
    }

    // Для oracle каждый пропуск и порядок потребления RNG остаются исходными.
    void trial(Cell owner, int t, SwampRandom random, Consumer<SwampMicroMark> receiver) {
        double x = 36 * owner.x() - 2 + 40 * random.next();
        double y = 36 * owner.y() - 1 + 38 * random.next();
        double wet = at(SwampMaterial.WET, x, y);
        if (wet < .12) {
            return;
        }
        if (at(SwampMaterial.POOLS, x, y) > .32) {
            double l = random.next();
            double length = .8 + l * l * 5;
            if (at(SwampMaterial.POOLS, x + length, y) >= .31) {
                var band = t % 3 == 0 ? SwampMicroBand.REFLECTION : SwampMicroBand.GLINT;
                receiver.accept(new SwampMicroMark(band, x, y, length * .4, -.29,
                        length * .6, .18, -length * .56, .35));
            }
        } else if (random.next() < wet * .76) {
            double s = random.next() * 1.9 + .6;
            double u = .26 + random.next() * 1.55;
            receiver.accept(new SwampMicroMark(SwampMicroBand.GRASS, x, y, -.33 * u, -s, .93 * u, s * .91));
            receiver.accept(new SwampMicroMark(SwampMicroBand.TIPS, x + .42, y, u, -s * .77, .49 - u, s * .64));
        }
    }

    float at(SwampMaterial material, double x, double y) {
        return field.at(material, Math.toIntExact(Math.round(x)), Math.toIntExact(Math.round(y)));
    }

    static SwampRandom ownerRandom(long fingerprint, Cell owner) {
        // Отдельная фаза и отдельный мировой владелец: регион не сдвигает поток.
        long seed = fingerprint ^ (long) owner.x() * 0x9e3779b9L
                ^ (long) owner.y() * 0x85ebca6bL ^ 0x4f1bbcdc6a50d27dL;
        return new SwampRandom((int) (seed ^ (seed >>> 32)));
    }
}
