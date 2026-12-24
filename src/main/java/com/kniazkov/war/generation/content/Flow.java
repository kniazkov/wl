package com.kniazkov.war.generation.content;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

/** Целочисленный поток минимальной стоимости. Одно назначение занимает одно место в замке. */
final class Flow {
    static final class Node {
        private final List<Edge> exits = new ArrayList<>();
        private long distance;
        private Edge previous;
        private boolean queued;

        Edge link(Node target, int capacity, long price) {
            var edge = new Edge(target, capacity, price);
            var reverse = new Edge(this, 0, -price);
            edge.reverse = reverse;
            reverse.reverse = edge;
            exits.add(edge);
            target.exits.add(reverse);
            return edge;
        }
    }

    static final class Edge {
        private final Node target;
        private final long price;
        private Edge reverse;
        private int left;

        private Edge(Node target, int capacity, long price) {
            this.target = target;
            left = capacity;
            this.price = price;
        }

        boolean available() {
            return left > 0;
        }

        void use() {
            left--;
            reverse.left++;
        }
    }

    private final List<Node> nodes = new ArrayList<>();
    final Node source = node();
    final Node sink = node();

    Node node() {
        var node = new Node();
        nodes.add(node);
        return node;
    }

    // Обратные дуги позволяют освободить уже занятый слот и перенести прежний тип в другой замок.
    boolean complete() {
        while (source.exits.stream().anyMatch(Edge::available)) {
            if (!shortest()) {
                return false;
            }
            Node at = sink;
            while (at != source) {
                var edge = at.previous;
                edge.use();
                at = edge.reverse.target;
            }
        }
        return true;
    }

    private boolean shortest() {
        for (var node : nodes) {
            node.distance = Long.MAX_VALUE;
        }
        Queue<Node> queue = new ArrayDeque<>();
        source.distance = 0;
        queue.add(source);
        while (!queue.isEmpty()) {
            Node from = queue.remove();
            from.queued = false;
            for (var edge : from.exits) {
                if (edge.available() && from.distance + edge.price < edge.target.distance) {
                    relax(queue, from, edge);
                }
            }
        }
        return sink.distance < Long.MAX_VALUE;
    }

    private void relax(Queue<Node> queue, Node from, Edge edge) {
        Node next = edge.target;
        next.distance = from.distance + edge.price;
        next.previous = edge;
        if (!next.queued) {
            queue.add(next);
            next.queued = true;
        }
    }
}
