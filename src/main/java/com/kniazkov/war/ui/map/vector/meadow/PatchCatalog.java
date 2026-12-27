package com.kniazkov.war.ui.map.vector.meadow;

import java.util.ArrayList;
import java.util.List;

/** Фиксированный небольшой набор размеров, оттенков и форм вместо отдельной геометрии на клетку. */
final class PatchCatalog {
    static final int COLORS = 4;
    static final int VARIANTS = 16;
    private static final List<PatchSample> SAMPLES = samples();

    private PatchCatalog() {
    }

    static int id(PatchKind kind, MeadowRandom random) {
        return (kind.ordinal() * COLORS + random.pick(COLORS)) * VARIANTS + random.pick(VARIANTS);
    }

    static PatchSample sample(int id) {
        return SAMPLES.get(id);
    }

    static int size() {
        return SAMPLES.size();
    }

    private static List<PatchSample> samples() {
        var result = new ArrayList<PatchSample>();
        for (var kind : PatchKind.values()) {
            for (int color = 0; color < COLORS; color++) {
                for (int variant = 0; variant < VARIANTS; variant++) {
                    result.add(new PatchSample(kind, color, variant));
                }
            }
        }
        return List.copyOf(result);
    }
}
