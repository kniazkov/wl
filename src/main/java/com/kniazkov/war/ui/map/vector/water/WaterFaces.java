package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;

/** Битовый индекс общих сторон: четыре бита суши и четыре бита устья на клетку. */
final class WaterFaces {
    private final LandscapeGeometry geography;
    private final byte[] flags;
    private final int shoreCount;
    private final int mouthCount;

    WaterFaces(LandscapeGeometry geography) {
        this.geography = geography;
        int size = size();
        flags = new byte[size * size];
        int shore = 0;
        int mouths = 0;
        for (int y = 0; y < size; y++) {
            WaterTopology.checkpoint();
            for (int x = 0; x < size; x++) {
                var owner = new Cell(x, y);
                if (geography.terrain(owner) != Terrain.WATER) {
                    continue;
                }
                int mask = mask(owner);
                flags[y * size + x] = (byte) mask;
                shore += Integer.bitCount(mask & 15);
                mouths += Integer.bitCount(mask >>> 4);
            }
        }
        shoreCount = shore;
        mouthCount = mouths;
    }

    private int mask(Cell owner) {
        int result = 0;
        for (int ordinal = 0; ordinal < 4; ordinal++) {
            var side = WaterSide.at(ordinal);
            var next = owner.step(side.outward());
            // Отсутствующий сосед не суша: край мира не порождает искусственное ребро.
            if (!geography.contains(next)) {
                continue;
            }
            var terrain = geography.terrain(next);
            if (terrain != Terrain.WATER) {
                result |= 1 << (ordinal + (terrain == Terrain.RIVER ? 4 : 0));
            }
        }
        return result;
    }

    int size() {
        return geography.size();
    }

    int slots() {
        return 4 * flags.length;
    }

    int shoreCount() {
        return shoreCount;
    }

    int mouthCount() {
        return mouthCount;
    }

    boolean contains(int id) {
        if (id < 0 || id >= slots()) {
            return false;
        }
        int bit = 1 << (id & 3);
        return (flags[id >>> 2] & (bit | bit << 4)) != 0;
    }

    int id(Cell owner, WaterSide side) {
        return geography.contains(owner) ? 4 * (owner.y() * size() + owner.x()) + side.ordinal() : -1;
    }

    WaterInterface edge(int id) {
        if (!contains(id)) {
            throw new IllegalArgumentException("Нет интерфейса открытой воды");
        }
        int index = id >>> 2;
        var owner = new Cell(index % size(), index / size());
        var side = WaterSide.at(id & 3);
        return new WaterInterface(owner, side, geography.terrain(owner.step(side.outward())));
    }

    int next(int id) {
        var edge = edge(id);
        var end = edge.to();
        int side = edge.side().ordinal();
        // При касании по углу возможны два выхода. Правый поворот
        // продолжает границу того же кардинального сектора воды.
        int right = outgoing(end, (side + 1) & 3);
        if (contains(right)) {
            return right;
        }
        int straight = outgoing(end, side);
        if (contains(straight)) {
            return straight;
        }
        int left = outgoing(end, (side + 3) & 3);
        return contains(left) ? left : -1;
    }

    private int outgoing(Cell corner, int direction) {
        var side = WaterSide.at(direction);
        return id(side.ownerAt(corner), side);
    }
}
