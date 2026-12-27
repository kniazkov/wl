package com.kniazkov.war.ui.map.vector.meadow;

import java.util.ArrayList;
import java.util.List;

/** Фиксированный каталог переиспользуемых локальных деталей, независимо от размера карты. */
public final class MeadowDetails {
    /** Вариантов каждого семейства. */
    public static final int VARIANTS = 8;
    private static final List<MeadowDetail> SAMPLES = create();

    private MeadowDetails() {
    }

    private static List<MeadowDetail> create() {
        var result = new ArrayList<MeadowDetail>();
        for (var family : DetailFamily.values()) {
            var shared = fixed(family);
            for (int variant = 0; variant < VARIANTS; variant++) {
                result.add(shared == null ? varied(family, variant) : shared);
            }
        }
        return List.copyOf(result);
    }

    private static MeadowDetail fixed(DetailFamily family) {
        // В макете эти силуэты постоянны; разнообразие даст преобразование экземпляра.
        return switch (family) {
            case CLOVER -> PlantDetails.clover();
            case TWIG -> NaturalDetails.twig();
            case MOUND -> NaturalDetails.mound();
            default -> null;
        };
    }

    private static MeadowDetail varied(DetailFamily family, int variant) {
        var random = new MeadowRandom((variant + 1) * 99173L + 37817);
        return switch (family) {
            case GRASS -> PlantDetails.leaves(random, false);
            case DOCK -> PlantDetails.leaves(random, true);
            case SPRIG -> PlantDetails.sprig(random);
            case STALK -> PlantDetails.stalks(random);
            case STONE -> NaturalDetails.stone(random);
            default -> throw new IllegalArgumentException("Семейство без локальных вариаций");
        };
    }

    /**
     * Номер общего образца для будущих экземпляров сцены.
     * @param family семейство
     * @param variant номер варианта внутри семейства
     * @return устойчивый номер образца
     */
    public static int id(DetailFamily family, int variant) {
        if (variant < 0 || variant >= VARIANTS) {
            throw new IndexOutOfBoundsException("Вариант детали вне каталога");
        }
        return family.ordinal() * VARIANTS + variant;
    }

    /**
     * Общий образец, не копия геометрии.
     * @param id номер общего образца
     * @return локальная неизменяемая деталь
     */
    public static MeadowDetail sample(int id) {
        return SAMPLES.get(id);
    }

    /** {@return фиксированное число общих образцов} */
    public static int sampleCount() {
        return SAMPLES.size();
    }
}
