package com.kniazkov.war.ui.map.vector.mountain;

/** Вычисляет ограниченные поля контакта, ничего не рисуя и не меняя мировую географию. */
public final class MountainContacts {
    private final MountainDomain domain;
    private final MountainNoise noise;
    private final MountainMaskRules rules;

    MountainContacts(MountainDomain domain, MountainNoise noise, MountainMaskRules rules) {
        this.domain = domain;
        this.noise = noise;
        this.rules = rules;
    }

    /**
     * Строит поля из маски того же мира. Исходный проектор уже не нужен.
     * @param plan выходная область и обязательный запас исходной маски
     * @param mask маска точного плана maskPlan()
     * @return независимый неизменяемый результат без ссылки на маску
     */
    public MountainContactField contact(MountainContactPlan plan, MountainMask mask) {
        MountainRandom.checkpoint();
        if (!plan.maskPlan().equals(mask.plan())) {
            throw new IllegalArgumentException("Недостаточный запас маски контакта гор");
        }
        var result = new MountainContactField.Buffer(plan);
        scatter(plan, mask, result);
        finish(plan.output(), result);
        return result.publish();
    }

    private void scatter(MountainContactPlan plan, MountainMask mask, MountainContactField.Buffer result) {
        var output = plan.output();
        // Только источники, способные внести вклад в результат; соседние
        // значения маски всегда читаются в глобальной, а не локальной сетке.
        int left = Math.max(domain.left() + 1, output.left() - 12);
        int right = Math.min(domain.right() - 1, output.right() + 5);
        int top = Math.max(domain.top() + 1, output.top() - 10);
        int bottom = Math.min(domain.top() + domain.screenRows() - 1, output.bottom());
        for (int y = top; y < bottom; y++) {
            MountainRandom.checkpoint();
            for (int x = left; x < right; x++) {
                scatterPoint(plan, mask, result, x, y);
            }
        }
    }

    private void scatterPoint(MountainContactPlan plan, MountainMask mask, MountainContactField.Buffer result,
                              int x, int y) {
        if (mask.base(x, y) < 1) {
            return;
        }
        if (mask.base(x, y + 1) < 1) {
            MountainContactKernel.DROP.scatter(plan, result, x, y);
        } else if (mask.base(x - 1, y) < 1 || mask.base(x + 1, y) < 1) {
            MountainContactKernel.SIDE.scatter(plan, result, x, y);
        }
    }

    private void finish(MountainProjectionPlan output, MountainContactField.Buffer result) {
        for (int y = output.top(); y < output.bottom(); y++) {
            MountainRandom.checkpoint();
            for (int x = output.left(); x < output.right(); x++) {
                int index = output.index(x, y);
                finishPoint(result, index, x, y);
            }
        }
    }

    private void finishPoint(MountainContactField.Buffer result, int index, int x, int y) {
        float toe = result.toe(index);
        float shadow = result.shadow(index);
        if (toe == 0 && shadow == 0) {
            return;
        }
        if (!domain.interior(x, y) || y >= domain.top() + domain.screenRows() - 1
                || rules.contactExcluded(x, y)) {
            result.finish(index, 0, 0);
            return;
        }
        if (toe != 0) {
            int i = x + MountainDomain.OFFSET;
            int j = y + MountainDomain.OFFSET;
            // В исходнике шум применяется один раз ПОСЛЕ максимума всех вкладов,
            // а не к каждому источнику; нулевые отсчёты остаются нулевыми.
            toe = (float) Math.max(0, toe + noise.value(i / 3.0, j / 3.0) * .16 + noise.value(i, j) * .11);
        }
        result.finish(index, toe, shadow);
    }
}
