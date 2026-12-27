package com.kniazkov.war.ui.map.vector.meadow;

import java.util.ArrayList;
import java.util.List;

/** Общий образец пяти слабых фоновых пятен группы, с размерами облака деталей в пикселях. */
record MeadowHalo(MeadowDetail detail, double width, double height) {
    private static final List<MeadowHalo> SAMPLES = create();

    private static List<MeadowHalo> create() {
        var result = new ArrayList<MeadowHalo>();
        for (var kind : MeadowGroupKind.values()) {
            for (int variant = 0; variant < MeadowDetails.VARIANTS; variant++) {
                result.add(build(kind, variant));
            }
        }
        return List.copyOf(result);
    }

    private static MeadowHalo build(MeadowGroupKind kind, int variant) {
        var random = new MeadowRandom(0x61a483e3L + kind.ordinal() * 99173L + variant * 1664525L);
        double width = random.between(6, 16);
        double height = random.between(3, 9);
        var builder = new DetailBuilder();
        for (int i = 0; i < 5; i++) {
            builder.oval(random.between(-4, 4), random.between(-2, 2), width * random.between(0.7, 1.6),
                    height * random.between(0.9, 1.8), kind.color(), 11);
        }
        return new MeadowHalo(builder.build(), width, height);
    }

    static int id(MeadowGroupKind kind, int variant) {
        return MeadowDetails.sampleCount() + kind.ordinal() * MeadowDetails.VARIANTS + variant;
    }

    static MeadowHalo sample(int id) {
        return SAMPLES.get(id - MeadowDetails.sampleCount());
    }

    static int count() {
        return SAMPLES.size();
    }
}
