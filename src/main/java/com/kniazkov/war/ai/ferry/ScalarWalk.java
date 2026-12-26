package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.turn.Computation;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.rules.movement.TravelParty;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.PriorityQueue;
import java.util.Set;

/** Точный P07 для одного воина без построения свидетеля. Особые действия используют общий P03. */
final class ScalarWalk {
    private final FleetBoard board;
    private final TimedWalk.Selection selection;
    private final Unit unit;
    private final ScalarMap map;
    private final Set<Cell> targets;
    private final ScalarLabels labels;
    private final PriorityQueue<Node> queue = new PriorityQueue<>(Comparator.comparingInt(Node::round)
            .thenComparingInt(Node::cell).thenComparingInt(Node::points));

    ScalarWalk(FleetBoard board, TimedWalk.Selection selection, Set<Cell> targets, Unit unit) {
        this.board = board;
        this.selection = selection;
        this.targets = targets;
        this.unit = unit;
        map = new ScalarMap(board, unit);
        labels = new ScalarLabels(map.count(), 2 * unit.type().movement());
    }

    Map<Cell, OptionalInt> search() {
        var result = new HashMap<Cell, OptionalInt>();
        var pending = new HashSet<>(targets);
        enqueue(map.index(selection.source()), unit.remainingMovement(), selection.round());
        while (!queue.isEmpty() && !pending.isEmpty()) {
            Computation.checkpoint();
            var node = queue.remove();
            if (!labels.known(node.cell(), node.points(), node.round())) {
                continue;
            }
            var cell = map.cell(node.cell());
            if (targets.contains(cell)) {
                // Полученная цель не открывает путь к остальным вражеским целям.
                if (pending.remove(cell)) {
                    result.put(cell, OptionalInt.of(node.round()));
                }
            } else {
                expand(node);
            }
        }
        pending.forEach(cell -> result.put(cell, OptionalInt.empty()));
        return Map.copyOf(result);
    }

    private void expand(Node node) {
        int full = map.refill(node.cell());
        int fromPrice = map.price(node.cell());
        map.neighbors(node.cell(), to -> {
            int price = map.price(to);
            if (fromPrice > 0 && price > 0 && !targets.contains(map.cell(to))) {
                ordinary(node, to, price, full);
            } else {
                special(node, to, full);
            }
        });
    }

    private void ordinary(Node node, int to, int price, int full) {
        ordinaryStep(to, node.points(), node.round(), price, full);
        if (full != node.points()) {
            ordinaryStep(to, full, node.round() + 1, price, full);
        }
    }

    private void ordinaryStep(int to, int points, int round, int price, int full) {
        int remaining = TravelParty.soloRemaining(points, full, price);
        if (remaining >= 0) {
            enqueue(to, remaining, round + (points < price ? 1 : 0));
        }
    }

    private void special(Node node, int to, int full) {
        var target = map.cell(to);
        boolean attack = targets.contains(target);
        if (!attack && (board.hostile(target, board.side()) || board.guarded(target))) {
            return;
        }
        specialStep(node, target, node.points(), node.round(), attack);
        if (full != node.points()) {
            specialStep(node, target, full, node.round() + 1, attack);
        }
    }

    private void specialStep(Node node, Cell target, int points, int round, boolean attack) {
        var position = new WalkBoard(board, selection.source(), map.cell(node.cell()),
                List.of(unit.withRemainingMovement(points)), selection.ids());
        var found = TimedTransition.forecast(position, target, attack, selection.excluded());
        if (found.isPresent()) {
            var forecast = found.orElseThrow();
            var after = forecast.lastStep().orElseThrow().after().get(unit.id());
            enqueue(map.index(target), after, round + forecast.arrival().orElseThrow().round());
        }
    }

    private void enqueue(int cell, int points, int round) {
        if (labels.accept(cell, points, round, map.refill(cell))) {
            queue.add(new Node(cell, points, round));
        }
    }

    private record Node(int cell, int points, int round) {
    }
}
