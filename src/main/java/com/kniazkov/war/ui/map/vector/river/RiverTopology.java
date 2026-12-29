package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Кардинальный граф русел с устойчивыми поперечными секциями без направления течения. */
public final class RiverTopology {
    static final List<Direction> CARDINAL = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);
    private final LandscapeGeometry geography;
    private final byte[] links;
    private final int[] groups;

    /**
     * Восстанавливает все настоящие связи и выбирает непересекающиеся пары.
     * @param geography исходная неизменяемая география
     */
    public RiverTopology(LandscapeGeometry geography) {
        this.geography = geography;
        int size = geography.size();
        links = new byte[size * size];
        groups = new int[links.length];
        Arrays.fill(groups, -1);
        for (int i = 0; i < links.length; i++) {
            if (i % size == 0) {
                RiverCancellation.check();
            }
            var cell = cell(i);
            if (geography.terrain(cell) == Terrain.RIVER) {
                groups[i] = i;
                links[i] = (byte) links(cell);
            }
        }
        RiverPairs.match(this, groups);
    }

    /** {@return исходная география без изменений} */
    public LandscapeGeometry geography() {
        return geography;
    }

    /** {@return имеется ли хотя бы одна настоящая клетка реки} */
    public boolean hasRiver() {
        for (int group : groups) {
            if (group >= 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Проверяет исходную реку, в том числе под мостом.
     * @param cell клетка, допускается за краем мира
     * @return принадлежность руслу
     */
    public boolean river(Cell cell) {
        return geography.contains(cell) && groups[index(cell)] >= 0;
    }

    /**
     * Выдаёт все связи с клетками RIVER, независимо от выбранной ширины.
     * @param cell клетка мира
     * @return направления соседей по стороне
     */
    public List<Direction> connections(Cell cell) {
        return directions(cell, 0);
    }

    /**
     * Выдаёт настоящие выходы в WATER; открытая вода не является звеном графа.
     * @param cell клетка мира
     * @return направления выходов
     */
    public List<Direction> mouths(Cell cell) {
        return directions(cell, 4);
    }

    /**
     * Выдаёт партнёра по ширине, если найдено обоснованное расширение.
     * @param cell клетка мира
     * @return сосед по поперечнику, а не произвольный поворот
     */
    public Optional<Cell> partner(Cell cell) {
        if (!river(cell)) {
            return Optional.empty();
        }
        int paired = partner(index(cell));
        return paired < 0 ? Optional.empty() : Optional.of(cell(paired));
    }

    /** {@return полезная нагрузка компактных массивов графа в байтах} */
    public long bytes() {
        return (long) links.length * (Byte.BYTES + Integer.BYTES);
    }

    int index(Cell cell) {
        return cell.y() * geography.size() + cell.x();
    }

    Cell cell(int index) {
        return new Cell(index % geography.size(), index / geography.size());
    }

    int length() {
        return groups.length;
    }

    int partner(int index) {
        int value = groups[index];
        return value < 0 || value == index ? -1 : value;
    }

    int owner(int index) {
        int pair = partner(index);
        return pair < 0 ? index : Math.min(index, pair);
    }

    int flags(int index) {
        return Byte.toUnsignedInt(links[index]);
    }

    boolean connected(int index, int direction) {
        return (flags(index) & 1 << direction) != 0;
    }

    boolean mouth(int index, int direction) {
        return (flags(index) & 1 << (direction + 4)) != 0;
    }

    int neighbor(int index, int direction) {
        var next = cell(index).step(CARDINAL.get(direction));
        return geography.contains(next) ? index(next) : -1;
    }

    private int links(Cell cell) {
        int mask = 0;
        for (int i = 0; i < CARDINAL.size(); i++) {
            var next = cell.step(CARDINAL.get(i));
            if (geography.contains(next)) {
                var terrain = geography.terrain(next);
                if (terrain == Terrain.RIVER) {
                    mask |= 1 << i;
                } else if (terrain == Terrain.WATER) {
                    mask |= 1 << (i + 4);
                }
            }
        }
        return mask;
    }

    private List<Direction> directions(Cell cell, int shift) {
        if (!river(cell)) {
            return List.of();
        }
        int mask = flags(index(cell)) >> shift;
        var result = new ArrayList<Direction>(4);
        for (int i = 0; i < CARDINAL.size(); i++) {
            if ((mask & 1 << i) != 0) {
                result.add(CARDINAL.get(i));
            }
        }
        return List.copyOf(result);
    }
}
