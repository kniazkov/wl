package com.kniazkov.war.ui.map.vector.river;

import java.util.Arrays;

/** Индексированная куча: на каждую вершину не более одного элемента. */
final class RiverArcHeap {
    private final int[] queue;
    private final int[] positions;
    private int size;

    RiverArcHeap(int capacity) {
        queue = new int[capacity];
        positions = new int[capacity];
        Arrays.fill(positions, -1);
    }

    boolean empty() {
        return size == 0;
    }

    void decrease(int vertex, double[] weights) {
        int pos = positions[vertex];
        if (pos < 0) {
            pos = size++;
        }
        while (pos > 0) {
            int parent = (pos - 1) / 2;
            int other = queue[parent];
            if (weights[other] <= weights[vertex]) {
                break;
            }
            put(pos, other);
            pos = parent;
        }
        put(pos, vertex);
    }

    int remove(double[] weights) {
        int result = queue[0];
        positions[result] = -1;
        int last = queue[--size];
        if (size > 0) {
            descend(last, weights);
        }
        return result;
    }

    private void descend(int last, double[] weights) {
        int pos = 0;
        while (pos * 2 + 1 < size) {
            int child = pos * 2 + 1;
            if (child + 1 < size && weights[queue[child + 1]] < weights[queue[child]]) {
                child++;
            }
            if (weights[last] <= weights[queue[child]]) {
                break;
            }
            put(pos, queue[child]);
            pos = child;
        }
        put(pos, last);
    }

    private void put(int position, int vertex) {
        queue[position] = vertex;
        positions[vertex] = position;
    }
}
