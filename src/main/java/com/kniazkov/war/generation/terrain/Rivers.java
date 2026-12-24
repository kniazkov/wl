package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Terrain;
import java.util.Arrays;

/**
 * Многоточечный поиск от водоёмов. Каждый шаг по найденному руслу сокращает путь до воды на один.
 * При равной длине выбираем путь с меньшим числом холмов.
 */
final class Rivers {
    private final Field field;
    private final int[] queue;
    private final int[] distance;
    private final int[] hills;

    Rivers(Field field) {
        this.field = field;
        queue = new int[field.tiles.length];
        distance = new int[queue.length];
        hills = new int[queue.length];
    }

    int carve(int reserve) {
        int replaced = 0;
        int left = reserve;
        while (left > 0) {
            int source = findSource(Math.min(left, field.size / 2));
            if (source < 0) {
                return -1;
            }
            replaced += hills[source];
            left -= distance[source];
            while (distance[source] > 0) {
                int next = downstream(source);
                field.tiles[source] = Terrain.RIVER;
                source = next;
            }
        }
        return replaced;
    }

    private int downstream(int position) {
        int cost = hills[position] - (field.tiles[position] == Terrain.HILLS ? 1 : 0);
        int chosen = -1;
        int choices = 0;
        for (int step : field.steps) {
            int next = position + step;
            if (distance[next] == distance[position] - 1 && hills[next] == cost) {
                if (field.random.nextInt(++choices) == 0) {
                    chosen = next;
                }
            }
        }
        return chosen;
    }

    private int findSource(int limit) {
        int count = mouths();
        int source = -1;
        int best = 0;
        for (int cursor = 0; cursor < count; cursor++) {
            int current = queue[cursor];
            if (distance[current] > 0) {
                int score = 4 * distance[current] + field.random.nextInt(distance[current] + 1);
                if (field.beside(current, Terrain.MOUNTAINS)) {
                    score += limit;
                }
                if (score > best) {
                    best = score;
                    source = current;
                }
            }
            if (distance[current] < limit) {
                count = expand(current, count);
            }
        }
        return source;
    }

    private int mouths() {
        Arrays.fill(distance, -1);
        int count = 0;
        for (int index = 0; index < field.tiles.length; index++) {
            Terrain type = field.tiles[index];
            if (type != null && type.water()) {
                queue[count++] = index;
                distance[index] = 0;
                hills[index] = 0;
            }
        }
        return count;
    }

    private int expand(int current, int count) {
        for (int step : field.steps) {
            int next = current + step;
            Terrain type = field.tiles[next];
            if (type != Terrain.PLAIN && type != Terrain.HILLS) {
                continue;
            }
            int cost = hills[current] + (type == Terrain.HILLS ? 1 : 0);
            if (distance[next] < 0) {
                queue[count++] = next;
                distance[next] = distance[current] + 1;
            } else if (distance[next] != distance[current] + 1 || hills[next] <= cost) {
                continue;
            }
            hills[next] = cost;
        }
        return count;
    }
}
