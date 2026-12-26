package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.turn.Computation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

/** Эталон P03 до устранения выделения отвергнутых меток, с прежним объектным компаратором. */
final class LegacyUniformRouteSearch {
    private static final Comparator<Node> ORDER = Comparator.comparingInt(Node::cost)
            .thenComparingLong(Node::serial);
    private static final Comparator<Node> PREFERENCE = Comparator.comparingInt(Node::cost)
            .thenComparing(Comparator.comparingInt(Node::overlap).reversed())
            .thenComparing(Comparator.comparingInt(Node::benefit).reversed());
    private final UniformRouteGrid grid;
    private final Node[] best;
    private final PriorityQueue<Node> queue = new PriorityQueue<>(ORDER);
    private final int origin;
    private final int target;
    private final boolean approach;
    private final Kind kind;
    private long serial;
    private int rejected;
    private int improved;
    private int stale;

    LegacyUniformRouteSearch(RouteCells rules, Kind kind, Set<Cell> previous, TravelParty.UniformPace pace) {
        grid = new UniformRouteGrid(rules, pace, previous);
        origin = grid.index(rules.group().origin());
        target = grid.index(rules.target());
        approach = rules.approach();
        this.kind = kind;
        best = new Node[grid.count()];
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
                stale++;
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
            enqueue(new Node(next, path, path.cost() + price, path.benefit() | grid.benefit(next),
                    path.overlap() + grid.overlap(next), serial++));
        }
        return true;
    }

    private void enqueue(Node next) {
        var old = best[next.cell()];
        if (old != null && PREFERENCE.compare(old, next) <= 0) {
            rejected++;
            return;
        }
        if (old != null) {
            improved++;
        }
        best[next.cell()] = next;
        queue.add(next);
    }

    Counts counts() {
        return new Counts(serial, rejected, improved, stale);
    }

    record Counts(long attempts, int rejected, int improved, int stale) {
    }

    private List<Cell> route(Node winner) {
        var result = new ArrayList<Cell>();
        for (var node = winner; node.parent() != null; node = node.parent()) {
            result.add(grid.cell(node.cell()));
        }
        Collections.reverse(result);
        return List.copyOf(result);
    }

    private record Node(int cell, Node parent, int cost, int benefit, int overlap, long serial) {
    }
}
