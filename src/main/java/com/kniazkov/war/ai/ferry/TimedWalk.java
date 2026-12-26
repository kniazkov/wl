package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.MovementAllowance;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import com.kniazkov.war.rules.movement.RouteForecast.Status;
import com.kniazkov.war.rules.movement.RouteGroup;
import com.kniazkov.war.rules.movement.RouteSchedule;
import com.kniazkov.war.core.turn.Computation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.PriorityQueue;
import java.util.Set;

/** Поиск срока вместо суммы цен. Каждый переход проверяется обычным P03 на соседнюю клетку. */
final class TimedWalk {
    private final FleetBoard board;
    private final Cell source;
    private final Set<Cell> targets;
    private final boolean timeline;
    private final Set<UnitId> ids;
    private final Set<UnitId> excluded;
    private final boolean attack;
    private final int startingRound;
    private final Map<Cell, List<Node>> labels = new HashMap<>();
    private final PriorityQueue<Node> queue;
    private long serial;

    TimedWalk(FleetBoard board, Request request) {
        this(board, new Selection(request.source(), request.ids(), request.round(), request.excluded()),
                Set.of(request.target()), request.attack(), true);
    }

    private TimedWalk(FleetBoard board, Selection selection, Set<Cell> targets, boolean attack, boolean timeline) {
        this.board = board;
        source = selection.source();
        this.targets = Set.copyOf(targets);
        ids = selection.ids();
        excluded = selection.excluded();
        this.attack = attack;
        this.timeline = timeline;
        startingRound = selection.round();
        var order = Comparator.comparingInt(Node::round).thenComparingInt(Node::length);
        if (timeline) {
            // Сохраняем прежний порядок выбора свидетеля для одиночного запроса.
            var target = targets.iterator().next();
            order = order.thenComparingInt(node -> distance(node.cell(), target));
        }
        queue = new PriorityQueue<>(order.thenComparingLong(Node::serial));
    }

    Optional<Walk> search() {
        return searchAll().values().stream().findFirst().map(node -> new Walk(node.round(), node.steps()));
    }

    static Map<Cell, OptionalInt> times(FleetBoard board, Selection selection, Set<Cell> targets) {
        var result = new TimedWalk(board, selection, targets, true, false).searchAll();
        var times = new HashMap<Cell, OptionalInt>();
        for (var target : targets) {
            var node = result.get(target);
            times.put(target, node == null ? OptionalInt.empty() : OptionalInt.of(node.round()));
        }
        return Map.copyOf(times);
    }

    private Map<Cell, Node> searchAll() {
        var units = board.units(source).stream().filter(unit -> ids.contains(unit.id())).toList();
        if (units.size() != ids.size() || units.isEmpty()) {
            return Map.of();
        }
        var result = new HashMap<Cell, Node>();
        enqueue(new Node(source, startingRound, units, null, null, 0, serial++));
        while (!queue.isEmpty() && result.size() < targets.size()) {
            Computation.checkpoint();
            var node = queue.remove();
            if (labels.get(node.cell()).stream().noneMatch(label -> label == node)) {
                continue;
            }
            if (targets.contains(node.cell())) {
                // Первый извлечённый срок минимален. Вражеская цель остаётся стеной даже после
                // получения её срока: без исполнения боя через неё нельзя пройти к другой цели.
                result.putIfAbsent(node.cell(), node);
            } else {
                expand(node);
            }
        }
        return result;
    }

    private void expand(Node node) {
        var position = position(node, node.units());
        var full = refill(position, node.units());
        for (var cell : position.neighbors(node.cell())) {
            var next = position.site(cell);
            if (targets.contains(next) || !position.hostile(next, board.side()) && !position.guarded(next)) {
                step(node, position, next, 0);
                if (!full.equals(node.units())) {
                    step(node, position(node, full), next, 1);
                }
            }
        }
    }

    private WalkBoard position(Node node, List<Unit> members) {
        return new WalkBoard(board, source, node.cell(), members, ids);
    }

    private void step(Node node, WalkBoard position, Cell to, int delay) {
        var group = new RouteGroup(position, board.side(), node.cell(), position.members());
        var forecast = new RouteSchedule(group).forecast(to, List.of());
        if (forecast.status() != Status.REACHED || !forecast.pauses().isEmpty()) {
            return;
        }
        var last = forecast.lastStep().orElseThrow();
        if (!allowed(node.cell(), to, last.action())) {
            return;
        }
        int round = node.round() + delay + forecast.arrival().orElseThrow().round();
        var units = node.units().stream().map(unit -> unit.withRemainingMovement(last.after().get(unit.id()))).toList();
        var step = timeline ? new AssaultStep(round, node.cell(), to, ids, last.action(), last.after()) : null;
        enqueue(new Node(to, round, units, timeline ? node : null, step, node.length() + 1, serial++));
    }

    private boolean allowed(Cell from, Cell to, Action action) {
        if (attack && targets.contains(to)) {
            return action == Action.ATTACK;
        }
        if (action == Action.BOARD) {
            return availableShip(to);
        }
        return action == Action.ENTER || action == Action.LAND && availableShip(from);
    }

    private boolean availableShip(Cell cell) {
        return board.units(cell).stream().anyMatch(unit -> !unit.type().canJoinGarrison()
                && !excluded.contains(unit.id()));
    }

    private void enqueue(Node next) {
        var same = labels.computeIfAbsent(next.cell(), ignored -> new ArrayList<>());
        if (same.stream().anyMatch(old -> dominates(old, next))) {
            return;
        }
        same.removeIf(old -> dominates(next, old));
        same.add(next);
        queue.add(next);
    }

    private boolean dominates(Node a, Node b) {
        if (a.round() > b.round()) {
            return false;
        }
        if (a.round() == b.round()) {
            return enough(a.units(), b.units());
        }
        // Ранний узел может дождаться следующего хода здесь. Если он принёс удвоенный
        // запас с другой клетки, сохраняем также его фактический остаток.
        return enough(a.units(), b.units()) || enough(refill(position(a, a.units()), a.units()), b.units());
    }

    private static boolean enough(List<Unit> first, List<Unit> second) {
        for (int i = 0; i < first.size(); i++) {
            if (first.get(i).remainingMovement() < second.get(i).remainingMovement()) {
                return false;
            }
        }
        return true;
    }

    private static List<Unit> refill(WalkBoard position, List<Unit> units) {
        boolean faster = MovementAllowance.doubled(position.units(position.current()));
        return units.stream().map(unit -> unit.withRemainingMovement(MovementAllowance.full(unit, faster))).toList();
    }

    private static int distance(Cell a, Cell b) {
        return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y()));
    }

    record Selection(Cell source, Set<UnitId> ids, int round, Set<UnitId> excluded) {
    }

    record Request(Cell source, Cell target, Set<UnitId> ids, boolean attack, int round, Set<UnitId> excluded) {
    }

    record Walk(int round, List<AssaultStep> steps) {
    }

    private record Node(Cell cell, int round, List<Unit> units, Node parent, AssaultStep step,
                        int length, long serial) {
        List<AssaultStep> steps() {
            var route = new ArrayList<AssaultStep>();
            for (var node = this; node.step() != null; node = node.parent()) {
                route.add(node.step());
            }
            Collections.reverse(route);
            return List.copyOf(route);
        }
    }
}
