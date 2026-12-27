package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.RasterScale;
import java.awt.Graphics2D;
import java.util.function.Consumer;

/** Потоковое размещение осыпи, одно решение для каждого мирового целочисленного центра. */
public final class MountainScree {
    private final MountainDomain domain;
    private final MountainMaskRules rules;

    MountainScree(MountainDomain domain, MountainMaskRules rules) {
        this.domain = domain;
        this.rules = rules;
    }

    /**
     * Перечисляет только фрагменты, пересекающие рабочую область, в мировом порядке строк.
     * В каждой независимой области виден тот же фрагмент; ни кэш, ни порядок
     * запросов не участвуют в его случайном выборе.
     * @param plan план осыпи
     * @param mask точная исходная маска плана контакта
     * @param contact поле контакта указанного плана
     * @param receiver получатель одного неизменяемого фрагмента
     */
    public void visit(MountainScreePlan plan, MountainMask mask, MountainContactField contact,
                      Consumer<MountainScreeFragment> receiver) {
        MountainRandom.checkpoint();
        var work = plan.contacts();
        if (!work.equals(contact.plan()) || !work.maskPlan().equals(mask.plan())) {
            throw new IllegalArgumentException("Недостаточная область исходной маски осыпи");
        }
        var centers = work.output();
        int left = Math.max(centers.left(), domain.left() + 1);
        int right = Math.min(centers.right(), domain.right() - 1);
        int top = Math.max(centers.top(), domain.top() + 1);
        int bottom = Math.min(centers.bottom(), domain.top() + domain.screenRows() - 1);
        for (int y = top; y < bottom; y++) {
            MountainRandom.checkpoint();
            for (int x = left; x < right; x++) {
                var fragment = candidate(x, y, contact.toe(x, y), mask.base(x, y));
                if (fragment != null && fragment.footprint().intersects(plan.area())
                        && !rules.screeExcluded(fragment)) {
                    receiver.accept(fragment);
                }
            }
        }
    }

    static MountainScreeFragment candidate(int x, int y, float toe, float base) {
        if (toe <= .15 || base >= 1.65) {
            return null;
        }
        // Исходные распределения p, r и цвета, но отдельный seed мирового центра:
        // разбиение на блоки никогда не сдвигает последовательность соседей.
        var random = new MountainRandom(new Cell(x, y), 3);
        if (random.getAsDouble() >= .20 * toe) {
            return null;
        }
        double radius = random.getAsDouble();
        return new MountainScreeFragment(x, y, .25 + radius * radius * 1.45, random.getAsDouble() < .55);
    }

    /**
     * Рисует поток фрагментов в мировых клетках, не меняя перо вызывающего кода.
     * @param pen мировое перо
     * @param plan план осыпи
     * @param mask исходная маска
     * @param contact поле контакта
     */
    public void draw(Graphics2D pen, MountainScreePlan plan, MountainMask mask, MountainContactField contact) {
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / RasterScale.CELL_PIXELS, 1.0 / RasterScale.CELL_PIXELS);
            var painter = new MountainScreePainter(local);
            visit(plan, mask, contact, painter::draw);
        } finally {
            local.dispose();
        }
    }
}
