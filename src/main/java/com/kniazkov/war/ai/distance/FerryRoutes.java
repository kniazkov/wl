package com.kniazkov.war.ai.distance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.rules.movement.RouteBoard;
import com.kniazkov.war.core.turn.Computation;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Optional;
import java.util.PriorityQueue;

/**
 * Достижимые берега из одной позиции корабля. Сначала поиск в ширину по воде,
 * затем общий поиск по суше от всех достижимых мест высадки. Корабль платит
 * за клетку воды одно очко, сухопутный участок оценивается по обычному рельефу.
 */
public final class FerryRoutes {
    private final MovementGraph graph;
    private final int passengers;
    private final int[] room;
    private final int[] distance;
    private final int[] previous;
    private final int[] seats;
    private final Path[] best;
    private final PriorityQueue<Path> queue = new PriorityQueue<>(Comparator.comparingInt(Path::cost)
            .thenComparingInt(Path::vertex).thenComparingInt(Path::berth));

    FerryRoutes(MovementGraph graph, Inspection view, Cell ship, int passengers) {
        this(graph, passengers);
        occupancy(view);
        sail(graph.vertex(ship));
        walk();
    }

    FerryRoutes(MovementGraph graph, RouteBoard board, Side side, Cell ship, int passengers) {
        this(graph, passengers);
        occupancy(board, side);
        sail(graph.vertex(ship));
        walk();
    }

    private FerryRoutes(MovementGraph graph, int passengers) {
        this.graph = graph;
        this.passengers = passengers;
        room = new int[graph.area()];
        Arrays.fill(room, UnitStack.FIELD_LIMIT);
        distance = new int[graph.area()];
        Arrays.fill(distance, -1);
        previous = new int[graph.area()];
        seats = new int[graph.area()];
        best = new Path[graph.area()];
    }

    private void occupancy(Inspection view) {
        for (var city : view.map().objects(MapObject.Type.CASTLE)) {
            var cell = city.origin();
            room[graph.vertex(cell)] = view.ownCastle(cell).isPresent() ? UnitStack.CASTLE_LIMIT : -1;
        }
        for (var stack : view.stackMarkers()) {
            int v = graph.vertex(stack.origin());
            if (stack.owner() == view.observer()) {
                room[v] -= stack.size();
            } else {
                room[v] = -1;
            }
        }
        for (var site : view.guardedRuinsCells()) {
            room[graph.vertex(site)] = -1;
        }
    }

    /** После виртуальной посадки и выходов собственные стеки уже не там, где были на исходном снимке. */
    private void occupancy(RouteBoard board, Side side) {
        for (int vertex = 0; vertex < graph.area(); vertex++) {
            var cell = graph.coordinates(vertex);
            if (graph.vertex(cell) == vertex) {
                int limit = board.castle(cell) ? UnitStack.CASTLE_LIMIT : UnitStack.FIELD_LIMIT;
                room[vertex] = board.hostile(cell, side) || board.guarded(cell) ? -1 : limit - board.occupied(cell);
            }
        }
    }

    private void sail(int start) {
        int[] pending = new int[graph.area()];
        pending[0] = start;
        distance[start] = 0;
        seats[start] = room[start] + passengers;
        int end = 1;
        for (int i = 0; i < end; i++) {
            int v = pending[i];
            boolean open = graph.cost(MovementProfile.LAND, v) == 0;
            for (int j = 0; j < graph.degree(v); j++) {
                int next = graph.neighbor(v, j);
                if (open && graph.cost(MovementProfile.LAND, next) > 0) {
                    offer(new Path(next, v, next, distance[v], 0));
                }
                if (navigable(next)) {
                    previous[next] = v;
                    seats[next] = Math.min(seats[v], room[next] - 1);
                    distance[next] = distance[v] + 1;
                    pending[end++] = next;
                }
            }
        }
    }

    private boolean navigable(int v) {
        return distance[v] < 0 && graph.cost(MovementProfile.SHIP, v) > 0 && room[v] > passengers;
    }

    private void offer(Path path) {
        int cell = path.vertex();
        if (best[cell] != null && best[cell].cost() <= path.cost()) {
            return;
        }
        best[cell] = path;
        if (room[cell] >= Math.max(1, passengers)) {
            queue.add(path);
        }
    }

    private void walk() {
        while (!queue.isEmpty()) {
            Computation.checkpoint();
            var path = queue.remove();
            int v = path.vertex();
            if (best[v] != path) {
                continue;
            }
            for (int i = 0; i < graph.degree(v); i++) {
                int next = graph.neighbor(v, i);
                int price = graph.cost(MovementProfile.LAND, next);
                if (price > 0) {
                    offer(new Path(next, path.berth(), path.bank(), path.sailing(), path.walking() + price));
                }
            }
        }
    }

    /**
     * Находит место посадки со стороны берега или место высадки у выбранной цели.
     * Занятый противником замок может только закончить путь.
     * @param cell клетка сбора либо конечная цель
     * @return лучший доступный переход
     */
    public Optional<Crossing> to(Cell cell) {
        var path = best[graph.vertex(cell)];
        return Optional.ofNullable(path).map(p -> new Crossing(graph.coordinates(p.berth()),
                graph.coordinates(p.bank()), p.sailing(), p.walking(), seats[p.berth()]));
    }

    /**
     * Проверяет, лежит ли точка встречи на найденном кратчайшем пути до места высадки.
     * @param other клетка второго корабля
     * @param berth конечная точка водного участка
     * @return расстояние до встречи или ноль, если встреча не продвинет отряд
     */
    public int meeting(Cell other, Cell berth) {
        int goal = graph.vertex(berth);
        int via = graph.vertex(other);
        if (distance[via] <= 0 || distance[via] >= distance[goal]) {
            return 0;
        }
        while (distance[goal] > distance[via]) {
            goal = previous[goal];
        }
        return goal == via ? distance[via] : 0;
    }

    /**
     * Один путь от корабля до замка либо отряд на берегу с обратным подходом к месту посадки.
     * @param berth вода у берега
     * @param bank клетка суши рядом с кораблём
     * @param sailing расход корабля до места встречи
     * @param walking оценка наземного пути без двух очков за посадку или высадку
     * @param seats сколько пассажиров вместе с кораблём пропустит водный участок
     */
    public record Crossing(Cell berth, Cell bank, int sailing, int walking, int seats) {
    }

    private record Path(int vertex, int berth, int bank, int sailing, int walking) {
        int cost() {
            return sailing + 2 * walking;
        }
    }
}
