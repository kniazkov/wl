package com.kniazkov.war.ui.map.vector.meadow;

import java.util.function.IntPredicate;

/** Частоты и число деталей каждой группы из утверждённого renderMeadow. */
enum MeadowGroupKind {
    SPRIG(16, 4, 10, 0x7ABA54, DetailFamily.SPRIG, index -> index % 5 != 4),
    STONE(6, 3, 7, 0x326E3B, DetailFamily.STONE, index -> index < 4),
    STALK(9, 3, 7, 0x87BF50, DetailFamily.STALK, index -> index % 4 != 3),
    CLOVER(9, 4, 10, 0x326E3B, DetailFamily.CLOVER, index -> true),
    DIRT(3, 2, 4, 0xC38E44, DetailFamily.MOUND, index -> index < 2),
    STICK(4, 1, 4, 0x326E3B, DetailFamily.TWIG, index -> index == 0),
    DOCK(9, 2, 5, 0x326E3B, DetailFamily.DOCK, index -> true),
    GRASS(30, 1, 6, 0x326E3B, DetailFamily.GRASS, index -> false);

    private static final int TOTAL_WEIGHT = 86;
    private final int weight;
    private final int minimum;
    private final int maximum;
    private final int color;
    private final DetailFamily primary;
    private final IntPredicate belongs;

    MeadowGroupKind(int weight, int minimum, int maximum, int color, DetailFamily primary, IntPredicate belongs) {
        this.weight = weight;
        this.minimum = minimum;
        this.maximum = maximum;
        this.color = color;
        this.primary = primary;
        this.belongs = belongs;
    }

    static MeadowGroupKind pick(MeadowRandom random) {
        int index = random.pick(TOTAL_WEIGHT);
        for (var kind : values()) {
            if (index < kind.weight) {
                return kind;
            }
            index -= kind.weight;
        }
        throw new IllegalStateException("Неверные веса групп");
    }

    int members(MeadowRandom random) {
        return minimum + random.pick(maximum - minimum + 1);
    }

    int color() {
        return color;
    }

    DetailFamily family(int index, MeadowRandom random) {
        return belongs.test(index) ? primary : grass(random);
    }

    private static DetailFamily grass(MeadowRandom random) {
        return random.next() < 0.17 ? DetailFamily.DOCK : DetailFamily.GRASS;
    }

    double scale(DetailFamily family, int index, MeadowRandom random) {
        double size = random.between(0.7, 1.13);
        return switch (family) {
            case STONE -> size * (index == 0 ? 1.48 : 0.65);
            case DOCK -> size * (this == DOCK ? 1.22 : 0.87);
            case GRASS -> size * 0.87;
            default -> size;
        };
    }

    static double rotation(DetailFamily family, MeadowRandom random) {
        double degrees = switch (family) {
            case TWIG -> random.between(-60, 60);
            case CLOVER -> random.between(0, 120);
            default -> random.between(-15, 15);
        };
        return Math.toRadians(degrees);
    }
}
