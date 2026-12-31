package com.kniazkov.war.ui.map.vector;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import java.util.Optional;

/** Компактный неизменяемый источник географии только для изображения. */
public final class LandscapeGeometry {
    private static final Terrain[] TERRAIN = Terrain.values();
    private static final MapObject.Type[] OBJECTS = MapObject.Type.values();
    private static final int TERRAIN_MASK = 7;
    private static final int ROAD = 1 << 3;
    private static final int BRIDGE = 1 << 4;
    private static final int OBJECT_SHIFT = 5;
    private static final int ANCHOR_SHIFT = 8;
    private final int size;
    private final int[] cells;
    private final long fingerprint;

    /**
     * Читает географию один раз по обычному контракту карты, без сведений о партии.
     * @param map неизменяемая игровая карта
     */
    public LandscapeGeometry(WorldMap map) {
        size = map.size();
        if (size < 1 || size > 256) {
            throw new IllegalArgumentException("Недопустимый размер карты");
        }
        cells = new int[size * size];
        long hash = hash(0xcbf29ce484222325L, size);
        for (int row = 0; row < cells.length; row++) {
            int value = encode(map, new Cell(row % size, row / size));
            cells[row] = value;
            hash = hash(hash, value);
        }
        fingerprint = hash;
    }

    private int encode(WorldMap map, Cell cell) {
        int value = map.terrain(cell).ordinal() | (map.hasRoad(cell) ? ROAD : 0)
                | (map.hasBridge(cell) ? BRIDGE : 0);
        var object = map.objectAt(cell);
        if (object.isPresent()) {
            var site = object.orElseThrow();
            value |= (site.type().ordinal() + 1) << OBJECT_SHIFT;
            value |= index(site.origin()) << ANCHOR_SHIFT;
        }
        return value;
    }

    /** {@return сторона поля в клетках} */
    public int size() {
        return size;
    }

    /**
     * Проверяет границы, не нормализуя координаты в соседнюю строку.
     * @param cell проверяемая клетка
     * @return принадлежность миру
     */
    public boolean contains(Cell cell) {
        return cell.x() >= 0 && cell.x() < size && cell.y() >= 0 && cell.y() < size;
    }

    /**
     * Находит соседнюю клетку; на границе отсутствующий сосед не подменяется настоящим.
     * @param cell исходная клетка мира
     * @param direction направление
     * @return сосед либо пустой результат
     */
    public Optional<Cell> neighbor(Cell cell, Direction direction) {
        index(cell);
        var next = cell.step(direction);
        return contains(next) ? Optional.of(next) : Optional.empty();
    }

    /**
     * Исходный тип местности, в том числе река под мостом.
     * @param cell клетка мира
     * @return исходный рельеф
     */
    public Terrain terrain(Cell cell) {
        return TERRAIN[cells[index(cell)] & TERRAIN_MASK];
    }

    /**
     * Признак дороги, независимый от исходного рельефа.
     * @param cell клетка мира
     * @return есть ли дорога
     */
    public boolean hasRoad(Cell cell) {
        return (cells[index(cell)] & ROAD) != 0;
    }

    /**
     * Признак переправы, независимый от дороги и русла.
     * @param cell клетка мира
     * @return есть ли мост
     */
    public boolean hasBridge(Cell cell) {
        return (cells[index(cell)] & BRIDGE) != 0;
    }

    /**
     * Зарезервированная площадка по любой занимаемой клетке, включая четыре клетки замка.
     * @param cell клетка мира
     * @return объект с канонической координатой
     */
    public Optional<MapObject> objectAt(Cell cell) {
        int value = cells[index(cell)];
        int type = (value >>> OBJECT_SHIFT) & TERRAIN_MASK;
        if (type == 0) {
            return Optional.empty();
        }
        int origin = value >>> ANCHOR_SHIFT;
        return Optional.of(new MapObject(OBJECTS[type - 1], new Cell(origin % size, origin / size)));
    }

    /**
     * Исходная непрерывная поверхность равнины и холмов, без изменения игрового рельефа.
     * @param terrain тип клетки
     * @return поверхность общего грунта
     */
    public static boolean ground(Terrain terrain) {
        return terrain == Terrain.PLAIN || terrain == Terrain.HILLS;
    }

    /**
     * Подложка новой светотени продолжается под скалами, лесом и болотами; допустимость
     * травы и крупных групп по-прежнему определяется отдельными предикатами.
     * @param terrain исходный тип клетки
     * @return общая поверхность нового фона
     */
    public static boolean reliefGround(Terrain terrain) {
        return ground(terrain) || terrain == Terrain.MOUNTAINS || terrain == Terrain.FOREST || terrain == Terrain.SWAMP;
    }

    /**
     * Проверяет наличие исходного рельефа, не строя вторую карту.
     * @param terrain искомый тип
     * @return встречается ли этот тип в мире
     */
    public boolean hasTerrain(Terrain terrain) {
        for (int value : cells) {
            if ((value & TERRAIN_MASK) == terrain.ordinal()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Проверяет площадку для травы: все статические препятствия исключены целиком.
     * @param x мировая колонка
     * @param y мировая строка
     * @return свободная исходная равнина в границах мира
     */
    public boolean meadowCell(int x, int y) {
        return freeGround(x, y, false);
    }

    /**
     * Мелкая фактура грунта допускается на холмах, но не крупные луговые группы.
     * @param x мировая колонка
     * @param y мировая строка
     * @return свободная клетка общей поверхности
     */
    public boolean surfaceCell(int x, int y) {
        return freeGround(x, y, true);
    }

    private boolean freeGround(int x, int y, boolean hills) {
        if (x < 0 || x >= size || y < 0 || y >= size) {
            return false;
        }
        int value = cells[y * size + x];
        int terrain = value & TERRAIN_MASK;
        return (terrain == Terrain.PLAIN.ordinal() || hills && terrain == Terrain.HILLS.ordinal())
                && (value & (ROAD | BRIDGE | TERRAIN_MASK << OBJECT_SHIFT)) == 0;
    }

    /** {@return отпечаток только отображаемых географических слоёв, без номера партии} */
    public long fingerprint() {
        return fingerprint;
    }

    /**
     * Независимые псевдослучайные биты для образца фигуры. Вид элемента и номер
     * фиксирует конкретный рисующий слой; последовательность запросов значения не меняет.
     * @param cell каноническая клетка-владелец
     * @param layer слой рисунка
     * @param kind постоянный номер вида элемента внутри слоя
     * @param ordinal постоянный номер элемента данного вида в клетке
     * @return биты детерминированной вариации
     */
    public long variation(Cell cell, FigureLayer layer, int kind, int ordinal) {
        if (kind < 0 || ordinal < 0) {
            throw new IllegalArgumentException("Отрицательный номер элемента");
        }
        long value = hash(hash(fingerprint, index(cell)), layer.ordinal());
        return mix(hash(hash(value, kind), ordinal));
    }

    /** {@return точный объём полезной нагрузки упакованного массива, без заголовков Java} */
    public long cellBytes() {
        return (long) cells.length * Integer.BYTES;
    }

    private int index(Cell cell) {
        if (!contains(cell)) {
            throw new IndexOutOfBoundsException("Клетка за краем карты: " + cell);
        }
        return cell.y() * size + cell.x();
    }

    // 64-битное переполнение намеренно: фиксированный алгоритм без доступа к игровому RNG.
    private static long hash(long previous, int value) {
        return (previous ^ Integer.toUnsignedLong(value)) * 0x100000001b3L;
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }
}
