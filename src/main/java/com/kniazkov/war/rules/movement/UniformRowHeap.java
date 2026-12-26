package com.kniazkov.war.rules.movement;

import java.util.NoSuchElementException;

/** Ограниченная двоичная куча идентификаторов с порядком прежней PriorityQueue. */
final class UniformRowHeap {
    private final UniformArena arena;
    private final int[] data;
    private int size;

    UniformRowHeap(UniformArena arena, int limit) {
        this.arena = arena;
        data = new int[limit];
    }

    boolean add(int row) {
        assert row != UniformArena.NONE;
        if (size == data.length) {
            return false;
        }
        int index = size++;
        while (index > 0) {
            int parent = (index - 1) >>> 1;
            int other = data[parent];
            // Равная метка остаётся на прежнем месте, как в PriorityQueue.siftUp.
            if (arena.compareOrder(row, other) >= 0) {
                break;
            }
            data[index] = other;
            index = parent;
        }
        data[index] = row;
        return true;
    }

    int remove() {
        if (isEmpty()) {
            throw new NoSuchElementException("Пустая очередь P03");
        }
        int first = data[0];
        int last = data[--size];
        if (size > 0) {
            siftDown(last);
        }
        return first;
    }

    private void siftDown(int row) {
        int index = 0;
        int half = size >>> 1;
        while (index < half) {
            int child = (index << 1) + 1;
            int right = child + 1;
            // При равенстве детей выбираем левого, точно как PriorityQueue.siftDown.
            if (right < size && arena.compareOrder(data[child], data[right]) > 0) {
                child = right;
            }
            if (arena.compareOrder(row, data[child]) <= 0) {
                break;
            }
            data[index] = data[child];
            index = child;
        }
        data[index] = row;
    }

    boolean isEmpty() {
        return size == 0;
    }

    int size() {
        return size;
    }

    void reset() {
        size = 0;
    }
}
