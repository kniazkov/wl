package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CancellationException;

/**
 * Неизменяемая геометрия открытой воды для нового фона.
 * Не меняет карту, судоходность, правила восьмисвязного движения и источник случайности игры.
 */
public final class WaterTopology {
    private final LandscapeGeometry geography;
    private final WaterFaces faces;
    private final WaterBodies bodies;
    private final List<WaterContour> contours;

    /**
     * Подготавливает компактный клеточный индекс, без полноразмерного пиксельного поля.
     * @param geography исходная география сцены
     */
    public WaterTopology(LandscapeGeometry geography) {
        this.geography = Objects.requireNonNull(geography);
        faces = new WaterFaces(geography);
        bodies = new WaterBodies(geography);
        contours = new WaterContours(faces).build();
    }

    /** {@return исходная неизменяемая география, общая для других художников} */
    public LandscapeGeometry geography() {
        return geography;
    }

    /**
     * Тип клетки для численного поля: за краем продолжается ближайшая реальная клетка.
     * Это не создаёт клеток в игровой карте; контур не имеет искусственного берега.
     * @param x мировая колонка
     * @param y мировая строка
     * @return исходная местность после ограничения координаты
     */
    public Terrain clampedTerrain(int x, int y) {
        int last = geography.size() - 1;
        return geography.terrain(new Cell(Math.clamp(x, 0, last), Math.clamp(y, 0, last)));
    }

    /** {@return есть ли вообще открытая вода, в том числе на полностью водной карте} */
    public boolean hasWater() {
        return !bodies.all().isEmpty();
    }

    /** {@return объекты кардинально связной открытой воды в порядке первой клетки} */
    public List<WaterBody> bodies() {
        return bodies.all();
    }

    /**
     * Находит кардинальный массив настоящей открытой воды, не расширяя его на русло.
     * @param cell клетка
     * @return объект массива или пустой результат для суши, реки и вне карты
     */
    public Optional<WaterBody> body(Cell cell) {
        return bodies.body(cell);
    }

    /** {@return полезная нагрузка клеточных и контурных массивов без заголовков объектов Java} */
    public long indexBytes() {
        long cells = (long) geography.size() * geography.size();
        return 5 * cells + 4L * (shoreCount() + mouthCount());
    }

    /** {@return консервативная нагрузка вместе с очередью, временным путём и двумя битовыми картами} */
    public long preparationBytes() {
        long cells = (long) geography.size() * geography.size();
        long path = 4L * (shoreCount() + mouthCount());
        // До четырёх сторон на клетку, два BitSet; запас старого и
        // нового массива при росте каждого BitSet, округление к long.
        long masks = 32 * ((4 * cells + 63) / 64);
        return indexBytes() + Math.max(4 * cells, path + masks);
    }

    /** {@return число настоящих сухих береговых сторон} */
    public int shoreCount() {
        return faces.shoreCount();
    }

    /** {@return число настоящих общих сторон WATER и RIVER} */
    public int mouthCount() {
        return faces.mouthCount();
    }

    /** {@return открытые цепи затем замкнутые контуры, внутренний порядок каноничен} */
    public List<WaterContour> contours() {
        return contours;
    }

    /**
     * Выбирает ориентированные интерфейсы, касающиеся рабочей области.
     * Для отрезка включаются его концы, поэтому стороны на стыке доступны обоим блокам.
     * Клетка-владелец может находиться непосредственно за границей выборки.
     * @param area рабочая область в клеточных единицах
     * @return неизменяемый список в порядке владельца и стороны, без дублей
     */
    public List<WaterInterface> interfaces(WorldBounds area) {
        if (area.empty() || !hasWater()) {
            return List.of();
        }
        var result = new ArrayList<WaterInterface>();
        for (int y = lower(area.top()); y < upper(area.bottom()); y++) {
            checkpoint();
            for (int x = lower(area.left()); x < upper(area.right()); x++) {
                append(area, new Cell(x, y), result);
            }
        }
        return List.copyOf(result);
    }

    private void append(WorldBounds area, Cell owner, List<WaterInterface> result) {
        for (int ordinal = 0; ordinal < 4; ordinal++) {
            int id = faces.id(owner, WaterSide.at(ordinal));
            if (faces.contains(id)) {
                var edge = faces.edge(id);
                if (touches(area, edge)) {
                    result.add(edge);
                }
            }
        }
    }

    private static boolean touches(WorldBounds area, WaterInterface edge) {
        var a = edge.from();
        var b = edge.to();
        return Math.max(a.x(), b.x()) >= area.left() && Math.min(a.x(), b.x()) <= area.right()
                && Math.max(a.y(), b.y()) >= area.top() && Math.min(a.y(), b.y()) <= area.bottom();
    }

    private int lower(double value) {
        return Math.max(0, (int) Math.floor(Math.clamp(value, 0, geography.size())) - 1);
    }

    private int upper(double value) {
        return Math.min(geography.size(), (int) Math.ceil(Math.clamp(value, 0, geography.size())) + 1);
    }

    static void checkpoint() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Подготовка берега отменена");
        }
    }
}
