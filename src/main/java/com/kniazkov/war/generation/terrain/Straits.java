package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Terrain;
import java.util.ArrayList;
import java.util.List;

/**
 * Расширяет отдельные участки проливов. Центры внутренних морей у трёх и более берегов
 * выбираем раньше остальных. Между расширениями могут остаться узкие проходы.
 */
final class Straits {
    private final Field field;
    private final List<Integer> channel = new ArrayList<>();
    private final List<Integer> centers = new ArrayList<>();
    private final int junctions;
    private final int reach;
    private final int areaPerCenter;

    Straits(Field field, int[] owners) {
        this.field = field;
        reach = field.size / 32;
        int width = field.size / 8;
        areaPerCenter = width * width;
        for (int position : field.shuffled(Terrain.WATER)) {
            if (betweenShores(position, owners)) {
                channel.add(position);
                if (junction(position, owners)) {
                    addCenter(position);
                }
            }
        }
        junctions = centers.size();
        channel.forEach(this::addCenter);
    }

    // Сохраняем не меньше половины воды морей и озёр на прежнем месте.
    int budget(int water) {
        return Math.min(water / 2, centers.size() * areaPerCenter);
    }

    // Возвращаем воде ровно столько клеток, сколько удалось добавить к суше на других берегах.
    boolean open(int count) {
        var shore = new Frontier(field, Terrain.PLAIN);
        int extra = Math.min(count / 3, junctions * areaPerCenter);
        seed(shore, reach, junctions);
        int remaining = count - carve(shore, extra);
        seed(shore, field.size / 10, centers.size());
        return carve(shore, remaining) == remaining;
    }

    private boolean betweenShores(int position, int[] owners) {
        int mask = 0;
        for (int step : field.neighbors) {
            mask |= 1 << owners[position + step];
        }
        // Бит нуля соответствует воде и рамке. Массивы суши нумеруются от 1 до 10.
        return Integer.bitCount(mask >>> 1) >= 2;
    }

    private boolean junction(int position, int[] owners) {
        int x = position % field.stride;
        int y = position / field.stride;
        int mask = 0;
        for (int row = Math.max(1, y - reach); row <= Math.min(field.size, y + reach); row++) {
            for (int column = Math.max(1, x - reach); column <= Math.min(field.size, x + reach); column++) {
                mask |= 1 << owners[row * field.stride + column];
            }
        }
        return Integer.bitCount(mask >>> 1) >= 3;
    }

    private void addCenter(int position) {
        if (!near(position, field.size / 5, centers.size())) {
            centers.add(position);
        }
    }

    private void seed(Frontier shore, int radius, int count) {
        for (int position : channel) {
            if (near(position, radius, count)) {
                shore.extend(position);
            }
        }
    }

    private boolean near(int position, int radius, int count) {
        for (int index = 0; index < count; index++) {
            int center = centers.get(index);
            int dx = center % field.stride - position % field.stride;
            int dy = center / field.stride - position / field.stride;
            if (dx * dx + dy * dy <= radius * radius) {
                return true;
            }
        }
        return false;
    }

    private int carve(Frontier shore, int count) {
        int flooded = 0;
        while (flooded < count) {
            int next = shore.take();
            if (next < 0) {
                break;
            }
            if (removable(next)) {
                field.tiles[next] = Terrain.WATER;
                shore.extend(next);
                flooded++;
            }
        }
        return flooded;
    }

    // Соседи идут по кругу. Одна непрерывная дуга суши не распадётся при удалении центра.
    // Три соседа с водой позволяют расширять берег без длинных одноклеточных проток.
    private boolean removable(int position) {
        int groups = 0;
        int water = 0;
        int last = field.neighbors[field.neighbors.length - 1];
        boolean before = field.tiles[position + last] == Terrain.PLAIN;
        for (int offset : field.neighbors) {
            Terrain tile = field.tiles[position + offset];
            boolean land = tile == Terrain.PLAIN;
            if (!before && land) {
                groups++;
            }
            if (tile == Terrain.WATER) {
                water++;
            }
            before = land;
        }
        return groups == 1 && water >= 3;
    }
}
