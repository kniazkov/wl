package com.kniazkov.war.ui.map.vector.water;

/** Формулы первого цикла оголённых слоёв земли из water.html. */
final class BankStratumGenerator {
    private final Sample bank;
    private final Sample hill;
    private final Sample distance;
    private final ShoreNoise noise;

    BankStratumGenerator(Sample bank, Sample hill, Sample distance, ShoreNoise noise) {
        this.bank = bank;
        this.hill = hill;
        this.distance = distance;
        this.noise = noise;
    }

    BankStratum trial(int x, int y, WaveRandom random) {
        // Перестановка чистых предикатов не изменяет потребление RNG.
        // Дорогой материал BANK вычисляется только после веса и градиента.
        if (hill.at(x, y) < .32 || distance.at(x, y + 1) < distance.at(x, y - 1)) {
            return null;
        }
        float material = bank.at(x, y);
        if (material < .12 || material > .27 || random.next() > .56) {
            return null;
        }
        double radius = .6 + random.next() * 1.6;
        int depth = depth(x, y);
        if (depth < 1) {
            return null;
        }
        // В исходной таблице четыре защитных узла перед мировым нулём.
        double lean = 1.65 * noise.at((x + 4) * .17, (y + 4) * .23);
        return new BankStratum(x, y, radius, depth, lean);
    }

    private int depth(int x, int y) {
        int z = 0;
        while (z < 9 && distance.at(x, y + z + 1) < -1 && bank.at(x, y + z + 1) > .14) {
            z++;
        }
        return z;
    }

    /** Чистый региональный Float32 отсчёт в логических координатах. */
    @FunctionalInterface
    interface Sample {
        float at(int x, int y);
    }
}
