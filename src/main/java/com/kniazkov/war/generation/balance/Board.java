package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

/** Неизменяемые для всей попытки цены входа, позиции для атаки и номера храмов. */
final class Board {
    static final int NEVER = Integer.MAX_VALUE;
    final WorldMap map;
    final int stride;
    final int area;
    final int[] steps;
    final int[] temples;
    final int levels;
    final boolean[] castle;
    final Map<Cell, int[]> walls = new LinkedHashMap<>();
    final List<int[]> ruins = new ArrayList<>();
    private final Map<MovementProfile, int[]> prices = new EnumMap<>(MovementProfile.class);

    Board(WorldMap map) {
        this.map = map;
        stride = map.size() + 2;
        area = stride * stride;
        steps = new int[] {1, stride + 1, stride, stride - 1, -1, -stride - 1, -stride, 1 - stride};
        temples = new int[area];
        int count = 0;
        for (var temple : map.objects(Type.TEMPLE)) {
            temples[index(temple.origin())] = 1 << count++;
        }
        levels = count + 1;
        castle = new boolean[area];
        for (var town : map.objects(Type.CASTLE)) {
            walls.put(town.origin(), ring(town));
            for (int tile : square(town.origin())) {
                castle[tile] = true;
            }
        }
        for (var site : map.objects(Type.RUINS)) {
            ruins.add(ring(site));
        }
    }

    int index(Cell cell) {
        return (cell.y() + 1) * stride + cell.x() + 1;
    }

    Cell cell(int tile) {
        return new Cell(tile % stride - 1, tile / stride - 1);
    }

    int[] square(Cell origin) {
        int tile = index(origin);
        return new int[] {tile, tile + 1, tile + stride, tile + stride + 1};
    }

    private int[] ring(MapObject site) {
        return StreamSupport.stream(map.ring(site, 1).spliterator(), false).mapToInt(this::index).toArray();
    }

    int[] costs(MovementProfile profile) {
        return prices.computeIfAbsent(profile, this::load);
    }

    // До первого боя нельзя войти в чужой замок. Руины закрыты и для полёта.
    private int[] load(MovementProfile profile) {
        int[] result = new int[area];
        for (int y = 0; y < map.size(); y++) {
            for (int x = 0; x < map.size(); x++) {
                var cell = new Cell(x, y);
                int tile = index(cell);
                if (!castle[tile] && map.objectAt(cell).filter(o -> o.type() == Type.RUINS).isEmpty()) {
                    result[tile] = profile.entryCost(map, cell).orElse(0);
                }
            }
        }
        return result;
    }
}
