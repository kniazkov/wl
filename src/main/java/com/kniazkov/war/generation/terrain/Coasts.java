package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Terrain;

/** Выращивает сушу от разнесённых начальных клеток, сохраняя проливы в том числе по диагонали. */
final class Coasts {
    private final Field field;
    private final int[] owners;
    private final Frontier shore;

    Coasts(Field field) {
        this.field = field;
        owners = new int[field.tiles.length];
        shore = new Frontier(field, Terrain.WATER);
    }

    boolean grow(int count, int area) {
        int[] origins = new int[count];
        for (int index = 0; index < count; index++) {
            int origin = farthest(origins, index);
            if (field.tiles[origin] != Terrain.WATER || neighbor(origin) != 0) {
                return false;
            }
            origins[index] = origin;
            claim(origin, index + 1);
        }
        int remaining = area - count;
        if (extend(remaining) != remaining) {
            return false;
        }
        if (count == 1) {
            return true;
        }
        var straits = new Straits(field, owners);
        int limit = straits.budget(field.size * field.size - area);
        int added = extend(limit);
        return straits.open(added);
    }

    private int extend(int limit) {
        int remaining = limit;
        while (remaining > 0) {
            int position = shore.take();
            if (position < 0) {
                break;
            }
            int owner = neighbor(position);
            if (owner > 0) {
                claim(position, owner);
                remaining--;
            }
        }
        return limit - remaining;
    }

    private void claim(int position, int owner) {
        owners[position] = owner;
        field.tiles[position] = Terrain.PLAIN;
        shore.extend(position);
    }

    private int neighbor(int position) {
        int owner = 0;
        for (int step : field.neighbors) {
            int other = owners[position + step];
            if (other != 0) {
                if (owner != 0 && owner != other) {
                    return -1;
                }
                owner = other;
            }
        }
        return owner;
    }

    private int farthest(int[] origins, int count) {
        int best = -1;
        int distance = -1;
        int margin = field.size / 6;
        for (int attempt = 0; attempt < 32; attempt++) {
            int x = field.random.nextInt(margin, field.size - margin) + 1;
            int y = field.random.nextInt(margin, field.size - margin) + 1;
            int nearest = Integer.MAX_VALUE;
            for (int index = 0; index < count; index++) {
                int dx = x - origins[index] % field.stride;
                int dy = y - origins[index] / field.stride;
                nearest = Math.min(nearest, dx * dx + dy * dy);
            }
            if (nearest > distance) {
                distance = nearest;
                best = y * field.stride + x;
                if (count == 0) {
                    break;
                }
            }
        }
        return best;
    }
}
