package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.WaveOwners;

/** Ограниченный регион продольного flush и точное верхнее число испытаний владельцев. */
public final class RiverStreakPlan {
    static final int PATCH_SIDE = 100;
    private static final int HALO = 24;
    private static final int OWNER_REACH = 96;
    private static final int CELL = RasterScale.CELL_PIXELS;

    private final ShorePlan visible;
    private final int trials;
    private final RiverPerspective owner;

    RiverStreakPlan(ShorePlan visible, int trials, RiverPerspective owner) {
        expanded(visible);
        if (trials < 0) {
            throw new IllegalArgumentException("Отрицательное число следов");
        }
        this.visible = visible;
        this.trials = trials;
        this.owner = owner;
    }

    /** {@return видимая рабочая область} */
    public ShorePlan visible() {
        return visible;
    }

    /** {@return верхнее число фигур всех достижимых владельцев} */
    public int trials() {
        return trials;
    }

    void validate(RiverPerspective perspective) {
        if (owner != perspective) {
            throw new IllegalArgumentException("План построен для другой географии");
        }
    }

    /** {@return первичное поле с обычным запасом} */
    public ShorePlan field() {
        return expanded(visible);
    }

    private static ShorePlan expanded(ShorePlan p) {
        return new ShorePlan(Math.subtractExact(p.left(), HALO), Math.subtractExact(p.top(), HALO),
                Math.addExact(p.right(), HALO), Math.addExact(p.bottom(), HALO));
    }

    static WaveOwners owners(ShorePlan p, int size) {
        // Смещение до 23.5, ход до 18, контроль .88, AA 4;
        // партнёр может быть на одну дополнительную клетку от владельца,
        // выступ настоящего устья — ещё 6. Не обрезаем целые следы.
        return new WaveOwners(lower(p.left(), size), lower(p.top(), size),
                upper(p.right(), size), upper(p.bottom(), size));
    }

    private static int lower(int coordinate, int size) {
        return Math.clamp(Math.floorDiv(coordinate - OWNER_REACH, CELL), 0, size);
    }

    private static int upper(int coordinate, int size) {
        return Math.clamp(Math.floorDiv(coordinate + OWNER_REACH, CELL) + 1, 0, size);
    }

    /**
     * Общие пять полей, байтовая маска и один завершённый составной путь.
     * За расширением основной области возможен один маленький запрос
     * целого следа; резерв его подготовки учитывается только в этой фазе.
     * @return консервативные рабочие байты
     */
    public long scratchBytes() {
        var p = field();
        long primary = 21L * p.width() * p.height();
        // M/Q/Q/Z: четыре типа, десять float координат. Начальная
        // ёмкость Path2D в пять типов на фигуру сразу даёт десять float,
        // поэтому массивы не растут и старый/новый буферы не сосуществуют.
        long path = 45L * trials;
        var patch = new ShorePlan(0, 0, PATCH_SIDE, PATCH_SIDE);
        long extra = RiverLandscapeField.scratchBytes(patch) + (long) PATCH_SIDE * PATCH_SIDE;
        return Math.max(RiverLandscapeField.scratchBytes(p), primary + path + extra);
    }
}
