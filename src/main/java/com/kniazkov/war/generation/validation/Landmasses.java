package com.kniazkov.war.generation.validation;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.newgame.Geography;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Массивы суши и разделяющие их водоёмы по исходной местности. Учитываем восемь направлений.
 * Горы остаются сушей, река под мостом остаётся водой. Нумерация суши начинается с единицы.
 */
public final class Landmasses {
    private static final Direction[] DIRECTIONS = Direction.values();

    private final WorldMap map;
    private final int[] labels;
    private final List<Integer> areas;
    private final int land;

    /**
     * Один раз обходит каждую клетку, включая мелкие острова без объектов.
     * @param map география после прокладки рек
     */
    public Landmasses(WorldMap map) {
        this.map = map;
        labels = new int[map.size() * map.size()];
        int[] queue = new int[labels.length];
        var sizes = new ArrayList<Integer>();
        int water = 0;
        int total = 0;
        for (int index = 0; index < labels.length; index++) {
            if (labels[index] == 0) {
                if (map.terrain(cell(index)).water()) {
                    mark(index, --water, queue);
                } else {
                    int area = mark(index, sizes.size() + 1, queue);
                    sizes.add(area);
                    total += area;
                }
            }
        }
        areas = List.copyOf(sizes);
        land = total;
    }

    /** {@return площадь всей суши, включая болота} */
    public int land() {
        return land;
    }

    /** {@return площади массивов в порядке первых клеток при построчном обходе} */
    public List<Integer> areas() {
        return areas;
    }

    /**
     * Определяет массив без повторного обхода.
     * @param cell клетка карты
     * @return номер участка или пустой результат на воде
     */
    public OptionalInt island(Cell cell) {
        if (!map.contains(cell)) {
            throw new IndexOutOfBoundsException(cell.toString());
        }
        int label = labels[index(cell)];
        return label > 0 ? OptionalInt.of(label) : OptionalInt.empty();
    }

    /**
     * Определяет водоём по той же разметке, что при поиске мест под приморские замки.
     * @param cell клетка карты
     * @return номер водоёма от единицы или пустой результат на суше
     */
    public OptionalInt waterBody(Cell cell) {
        if (!map.contains(cell)) {
            throw new IndexOutOfBoundsException(cell.toString());
        }
        int label = labels[index(cell)];
        return label < 0 ? OptionalInt.of(-label) : OptionalInt.empty();
    }

    /**
     * Сравнивает площади без округления процентов. На архипелаге проверяет число массивов
     * до расстановки, фактическое наличие на них замков проверяется после неё.
     * @param geography уже выбранный тип карты
     * @param continents сколько континентов выпало, для других режимов ноль
     * @return соответствует ли разбиение выбранному типу
     */
    public boolean matches(Geography geography, int continents) {
        int largest = areas.stream().mapToInt(Integer::intValue).max().orElse(0);
        return switch (geography) {
            case MAINLAND -> land > 0 && 10 * (land - largest) <= land;
            case CONTINENTS -> continents >= 2 && continents <= 4 && matchesContinents(continents);
            case ARCHIPELAGO -> areas.size() >= 5 && 5 * largest <= 2 * land;
            case RANDOM -> throw new IllegalArgumentException("Тип карты ещё не выбран");
        };
    }

    /**
     * Проверяет, найдутся ли на пяти разных островах площадки под замок у одного водоёма.
     * Берём проходимые квадраты 2 × 2 у воды, с которой можно атаковать прямо с корабля.
     * @return можно ли перейти к расстановке на архипелаге
     */
    public boolean hasIslandSites() {
        var coastal = new HashMap<Integer, Set<Integer>>();
        int limit = map.size() - MapObject.Type.CASTLE.size();
        for (int y = 0; y <= limit; y++) {
            for (int x = 0; x <= limit; x++) {
                Cell origin = new Cell(x, y);
                if (fits(origin) && register(origin, coastal)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean register(Cell origin, Map<Integer, Set<Integer>> coastal) {
        var site = new MapObject(MapObject.Type.CASTLE, origin);
        for (Cell cell : map.ring(site, 1)) {
            int sea = labels[index(cell)];
            if (sea < 0) {
                Set<Integer> islands = coastal.computeIfAbsent(sea, key -> new HashSet<>());
                islands.add(labels[index(origin)]);
                if (islands.size() >= 5) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean fits(Cell origin) {
        return passable(origin) && passable(origin.step(Direction.EAST))
                && passable(origin.step(Direction.SOUTH)) && passable(origin.step(Direction.SOUTH_EAST));
    }

    private boolean passable(Cell cell) {
        return labels[index(cell)] > 0 && map.hasGround(cell);
    }

    private boolean matchesContinents(int expected) {
        int large = 0;
        int smallArea = 0;
        for (int area : areas) {
            if (10 * area > land) {
                large++;
            } else {
                smallArea += area;
            }
        }
        return large == expected && 10 * smallArea <= land;
    }

    private int mark(int start, int label, int[] queue) {
        int count = 1;
        queue[0] = start;
        labels[start] = label;
        for (int cursor = 0; cursor < count; cursor++) {
            Cell current = cell(queue[cursor]);
            for (Direction direction : DIRECTIONS) {
                Cell next = current.step(direction);
                if (map.contains(next) && labels[index(next)] == 0 && map.terrain(next).water() == (label < 0)) {
                    labels[index(next)] = label;
                    queue[count++] = index(next);
                }
            }
        }
        return count;
    }

    private Cell cell(int index) {
        return new Cell(index % map.size(), index / map.size());
    }

    private int index(Cell cell) {
        return cell.y() * map.size() + cell.x();
    }
}
