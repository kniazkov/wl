package com.kniazkov.war.rules.recruitment;

import com.kniazkov.war.core.recruitment.KnightOffer;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

/** Розыгрыш цены и свиты по таблицам первой версии. Все данные конкретного найма принадлежат вызову. */
public enum OfferGenerator {
    /** Общий расчёт для человека и компьютера. */
    INSTANCE;

    private static final List<List<Integer>> WEIGHTS = List.of(
            List.of(65, 20, 8, 4, 2, 1),
            List.of(40, 30, 15, 8, 5, 2),
            List.of(20, 25, 25, 15, 10, 5),
            List.of(10, 15, 20, 25, 20, 10),
            List.of(5, 10, 15, 20, 25, 25));

    /**
     * Выбирает цену равновероятно среди доступных. Число спутников зависит только от выбранной цены.
     * @param gold золото после выплаты жалования
     * @param random генератор найма
     * @return предложение без привязки к замку
     * @throws IllegalArgumentException если нельзя оплатить даже минимальную цену
     */
    public KnightOffer draw(long gold, RandomGenerator random) {
        if (gold < KnightOffer.PRICE_STEP) {
            throw new IllegalArgumentException("Для найма недостаточно золота");
        }
        int count = (int) Math.min(gold, KnightOffer.MAX_PRICE) / KnightOffer.PRICE_STEP;
        int row = count == 1 ? 0 : random.nextInt(count);
        int size = size(WEIGHTS.get(row), random.nextInt(100));
        return new KnightOffer((row + 1) * KnightOffer.PRICE_STEP, companions(size, random));
    }

    private static int size(List<Integer> weights, int roll) {
        int upper = 0;
        for (int count = 0; count < weights.size(); count++) {
            upper += weights.get(count);
            if (roll < upper) {
                return count;
            }
        }
        throw new IllegalStateException("Неполная таблица численности свиты");
    }

    private static List<UnitType> companions(int size, RandomGenerator random) {
        UnitCatalog units = UnitCatalog.V1;
        var available = new ArrayList<>(List.of(units.wizard(), units.devil(), units.demon(), units.dragon()));
        var selected = new ArrayList<UnitType>(size);
        while (selected.size() < size) {
            UnitType type = available.get(random.nextInt(available.size()));
            selected.add(type);
            if (Collections.frequency(selected, type) == KnightOffer.limit(type)) {
                available.remove(type);
            }
        }
        return selected;
    }
}
