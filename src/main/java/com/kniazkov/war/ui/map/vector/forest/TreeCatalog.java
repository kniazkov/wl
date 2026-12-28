package com.kniazkov.war.ui.map.vector.forest;

import java.util.ArrayList;
import java.util.List;

/** Фиксированная галерея 12 лиственных и 12 хвойных форм исходного woodland(). */
public final class TreeCatalog {
    /** Число вариантов каждой формы. */
    public static final int FAMILY_SIZE = 12;
    private static final List<TreeSample> SAMPLES = create();

    private TreeCatalog() {
    }

    /** {@return число неизменяемых общих фигур вне зависимости от размера карты} */
    public static int size() {
        return SAMPLES.size();
    }

    /**
     * Возвращает тот же неизменяемый образец для каждой посадки и каждого рабочего блока.
     * @param index номер, 0..11 лиственные, 12..23 хвойные
     * @return общий образец
     */
    public static TreeSample sample(int index) {
        return SAMPLES.get(index);
    }

    private static List<TreeSample> create() {
        var random = new TreeRandom();
        var result = new ArrayList<TreeSample>(2 * FAMILY_SIZE);
        // Один поток фиксированной галереи mode=0; размещение деревьев его не потребляет.
        for (int i = 0; i < FAMILY_SIZE; i++) {
            result.add(new OakShape(random, TreePalette.oak(i)).build());
        }
        for (int i = FAMILY_SIZE; i < 2 * FAMILY_SIZE; i++) {
            result.add(new SpruceShape(random, TreePalette.spruce(i)).build());
        }
        return List.copyOf(result);
    }
}
