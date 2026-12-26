package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.turn.Computation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

/** Та же метрика и выбор свидетеля P03 для равномерных воинов без векторов остатков у каждой метки. */
final class UniformRouteSearch {
    private static final Comparator<Node> ORDER = Comparator.comparingInt(Node::cost)
            .thenComparingLong(Node::serial);
    private static final Comparator<Node> DIRECT_ORDER = new QueueOrder();
    private static final Comparator<Node> PREFERENCE =
            (left, right) -> left.comparePreference(right.cost(), right.benefit(), right.overlap());
    private final UniformRouteGrid grid;
    private final Node[] best;
    private final PriorityQueue<Node> queue;
    private final int origin;
    private final int target;
    private final boolean approach;
    private final Kind kind;
    private long serial;

    UniformRouteSearch(RouteCells rules, Kind kind, Set<Cell> previous, TravelParty.UniformPace pace) {
        this(rules, kind, previous, pace, null);
    }

    UniformRouteSearch(RouteCells rules, Kind kind, Set<Cell> previous, TravelParty.UniformPace pace,
                       UniformWorkspace workspace) {
        queue = new PriorityQueue<>(queueOrder(rules.group().board().map().size()));
        grid = new UniformRouteGrid(rules, pace, previous, workspace);
        origin = grid.index(rules.group().origin());
        target = grid.index(rules.target());
        approach = rules.approach();
        this.kind = kind;
        best = workspace == null ? new Node[grid.count()] : workspace.best();
    }

    Optional<List<Cell>> find() {
        if (origin == target) {
            return Optional.of(List.of());
        }
        enqueue(new Node(origin, null, 0, 0, 0, serial++));
        Node winner = null;
        while (!queue.isEmpty()) {
            Computation.checkpoint();
            var path = queue.remove();
            if (winner != null && path.cost() > winner.cost()) {
                break;
            }
            if (best[path.cell()] != path) {
                continue;
            }
            if (path.cell() == target) {
                winner = better(path, winner);
            } else if (!expand(path)) {
                // Цена не доказана для полного хода: весь запрос выполняет прежний поиск.
                return Optional.empty();
            }
        }
        return Optional.of(winner == null ? List.of() : route(winner));
    }

    static Comparator<Node> queueOrder(int size) {
        // Измеримый выигрыш прямого сравнения подтвердился на большой карте.
        // На малой и средней оставляем прежнюю очередь с исходным компаратором.
        return size == MapOptions.Size.LARGE.length() ? DIRECT_ORDER : ORDER;
    }

    static int compareOrder(Node left, Node right) {
        // Очередь использует только стоимость и номер вставки. Прямое сравнение
        // сохраняет прежнее равенство и не переполняется на границах int/long.
        int order = Integer.compare(left.cost(), right.cost());
        return order == 0 ? Long.compare(left.serial(), right.serial()) : order;
    }

    private static Node better(Node path, Node winner) {
        return winner == null || PREFERENCE.compare(path, winner) < 0 ? path : winner;
    }

    private boolean expand(Node path) {
        int count = grid.neighbors(path.cell());
        for (int index = 0; index < count; index++) {
            if (!visit(path, grid.neighbor(index))) {
                return false;
            }
        }
        return true;
    }

    private boolean visit(Node path, int next) {
        if (next == target && approach) {
            if (kind != Kind.APPROACH || grid.ground(path.cell())) {
                enqueue(new Node(next, path, path.cost(), path.benefit(), path.overlap(), serial++));
            }
            return true;
        }
        return ordinary(path, next);
    }

    private boolean ordinary(Node path, int next) {
        // Любой повтор клетки предком имел меньшую стоимость: положительный шаг
        // заведомо проигрывает уже обнаруженной метке. Пропуск отвергнутой метки
        // не меняет относительный serial принятых меток.
        var known = best[next];
        if (known != null && known.cost() <= path.cost()) {
            return true;
        }
        int price = grid.price(next);
        if (price == TravelParty.UniformPace.UNPROVEN) {
            return false;
        }
        if (price > 0) {
            ordinaryCandidate(path, next, price, known);
        }
        return true;
    }

    private void ordinaryCandidate(Node path, int next, int price, Node known) {
        int cost = path.cost() + price;
        int benefit = path.benefit() | grid.benefit(next);
        int overlap = path.overlap() + grid.overlap(next);
        // Даже отвергнутая метка занимала номер. Сохраняем исходные serial,
        // но при равном или худшем качестве не создаём новый объект.
        long number = serial++;
        if (known == null || known.comparePreference(cost, benefit, overlap) > 0) {
            accept(new Node(next, path, cost, benefit, overlap, number));
        }
    }

    private void enqueue(Node next) {
        var old = best[next.cell()];
        if (old != null && PREFERENCE.compare(old, next) <= 0) {
            return;
        }
        accept(next);
    }

    private void accept(Node next) {
        best[next.cell()] = next;
        queue.add(next);
    }

    private List<Cell> route(Node winner) {
        var result = new ArrayList<Cell>();
        for (var node = winner; node.parent() != null; node = node.parent()) {
            result.add(grid.cell(node.cell()));
        }
        Collections.reverse(result);
        return List.copyOf(result);
    }

    /** Именованный компаратор без композиции лямбд в горячем цикле очереди. */
    private static final class QueueOrder implements Comparator<Node> {
        @Override
        public int compare(Node left, Node right) {
            return compareOrder(left, right);
        }
    }

    record Node(int cell, Node parent, int cost, int benefit, int overlap, long serial) {
        int comparePreference(int otherCost, int otherBenefit, int otherOverlap) {
            int order = Integer.compare(cost, otherCost);
            if (order == 0) {
                order = Integer.compare(otherOverlap, overlap);
            }
            return order == 0 ? Integer.compare(otherBenefit, benefit) : order;
        }
    }
}
