package com.kniazkov.war.ai.distance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;

/** Поиск нескольких целей от одного отряда. Использует граф атласа и видимую занятость клеток. */
public final class TacticalRoutes {
    private static final int CASTLES = 8;
    private final MovementGraph graph;
    private final Site[] sites;
    private final boolean[] guarded;
    private final Cell[] visits;

    TacticalRoutes(MovementGraph graph, Inspection view) {
        this.graph = graph;
        sites = new Site[graph.area()];
        guarded = new boolean[graph.area()];
        visits = new Cell[graph.area()];
        for (var type : List.of(MapObject.Type.TEMPLE, MapObject.Type.LIBRARY)) {
            for (var object : view.map().objects(type)) {
                visits[graph.vertex(object.origin())] = object.origin();
            }
        }
        for (var castle : view.map().objects(MapObject.Type.CASTLE)) {
            var cell = castle.origin();
            sites[graph.vertex(cell)] = new Site(cell, view.ownerAt(cell).orElseThrow(), UnitStack.CASTLE_LIMIT, true);
        }
        for (var marker : view.stackMarkers()) {
            var cell = marker.origin();
            int capacity = marker.garrison() ? UnitStack.CASTLE_LIMIT : UnitStack.FIELD_LIMIT;
            sites[graph.vertex(cell)] = new Site(cell, marker.owner(), capacity - marker.size(), marker.garrison());
        }
        view.guardedRuinsCells().forEach(cell -> guarded[graph.vertex(cell)] = true);
    }

    /**
     * Находит цели в пределах хода и, при необходимости, ближайшие замки для дальнейшего похода.
     * Враг и охраняемые руины закрывают проход. Атака оплачивается с соседней клетки.
     * @param origin исходная клетка
     * @param side владелец движущегося отряда
     * @param profile способ движения
     * @param size численность группы
     * @param points доступные очки хода
     * @param campaign искать также объекты и дальние замки. Для руин нужен рыцарь
     * @return доступные цели с ценой действия
     */
    public List<Arrival> find(Cell origin, Side side, MovementProfile profile, int size, int points, boolean campaign) {
        return new Search(side, profile, size, points, campaign, 0).run(graph.vertex(origin));
    }

    /**
     * Ищет цели за два полных хода. Остаток первого хода сгорает, если его не хватает на очередной шаг.
     * @param origin исходная клетка
     * @param side владелец отряда
     * @param profile способ движения
     * @param size численность отряда
     * @param pace очки движения за один ход
     * @return цели с ценой, включающей неиспользованный остаток первого хода
     */
    public List<Arrival> twoTurns(Cell origin, Side side, MovementProfile profile, int size, int pace) {
        return within(origin, side, profile, size, pace, 2);
    }

    /**
     * Ищет цели за несколько полных ходов с потерей неиспользованных очков.
     * @param origin исходная клетка
     * @param side владелец отряда
     * @param profile способ движения
     * @param size численность отряда
     * @param pace очки движения за один ход
     * @param turns горизонт поиска
     * @return достижимые цели и затраты на подход
     */
    public List<Arrival> within(Cell origin, Side side, MovementProfile profile, int size, int pace, int turns) {
        return new Search(side, profile, size, turns * pace, false, pace).run(graph.vertex(origin));
    }

    /**
     * Ищет ближайший доступный для штурма замок с учётом границ ходов, занятых клеток и цены атаки.
     * @param origin исходная клетка нового воина
     * @param side сторона воина
     * @param profile способ движения
     * @param pace очки движения за один ход
     * @param turns число ходов с учётом хода выпуска
     * @return первый достижимый замок и цена штурма или пустой результат
     */
    public Optional<Arrival> firstCastle(Cell origin, Side side, MovementProfile profile, int pace, int turns) {
        var search = new Search(side, profile, 1, pace * turns, false, pace);
        search.nearest = true;
        search.run(graph.vertex(origin));
        return Optional.ofNullable(search.first);
    }

    /**
     * Достижимая занятая клетка или объект. Состав для посещения проверяет планировщик.
     * @param cell начало объекта или клетка отряда
     * @param points цена входа или подхода с атакой либо обследованием
     */
    public record Arrival(Cell cell, int points) {
    }

    private record Site(Cell cell, Owner owner, int free, boolean castle) {
    }

    private record Step(int vertex, int distance) {
    }

    private final class Search {
        private final Side side;
        private final MovementProfile profile;
        private final int size;
        private final int points;
        private final boolean campaign;
        private final int pace;
        private final int[] cost = new int[graph.area()];
        private final PriorityQueue<Step> queue = new PriorityQueue<>(
                Comparator.comparingInt(Step::distance).thenComparingInt(Step::vertex));
        private final List<Arrival> goals = new ArrayList<>();
        private int towns;
        private boolean nearest;
        private Arrival first;
        private boolean opponent;
        private int horizon = Integer.MAX_VALUE;

        Search(Side side, MovementProfile profile, int size, int points, boolean campaign, int pace) {
            this.side = side;
            this.profile = profile;
            this.size = size;
            this.points = points;
            this.campaign = campaign;
            this.pace = pace;
        }

        List<Arrival> run(int start) {
            Arrays.fill(cost, Integer.MAX_VALUE);
            cost[start] = 0;
            queue.add(new Step(start, 0));
            while (!queue.isEmpty() && first == null) {
                var current = queue.remove();
                int vertex = current.vertex();
                if (current.distance() != cost[vertex]) {
                    continue;
                }
                if (finished(current.distance())) {
                    break;
                }
                for (int i = 0; i < graph.degree(vertex); i++) {
                    visit(graph.neighbor(vertex, i), current.distance());
                }
            }
            return List.copyOf(goals);
        }

        private boolean finished(int distance) {
            if (distance <= points) {
                return false;
            }
            return !campaign || towns >= CASTLES && (opponent || distance > horizon);
        }

        private void visit(int vertex, int distance) {
            if (cost[vertex] <= distance) {
                return;
            }
            if (guarded[vertex]) {
                if (campaign) {
                    cost[vertex] = distance + 2;
                    goals.add(new Arrival(graph.coordinates(vertex), cost[vertex]));
                }
                return;
            }
            var site = sites[vertex];
            if (site != null && site.owner() != side) {
                attack(vertex, advance(distance, 2), site);
                return;
            }
            if (site == null || site.free() >= size) {
                enter(vertex, distance, site);
            }
        }

        private int advance(int distance, int price) {
            if (pace > 0 && price > pace) {
                return Integer.MAX_VALUE;
            }
            if (pace > 0) {
                int remaining = pace - distance % pace;
                if (remaining < price) {
                    return distance + remaining + price;
                }
            }
            return distance + price;
        }

        private void enter(int vertex, int distance, Site site) {
            int price = graph.cost(profile, vertex);
            int next = advance(distance, price);
            if (price == 0 || next >= cost[vertex]) {
                return;
            }
            cost[vertex] = next;
            queue.add(new Step(vertex, next));
            if (campaign && visits[vertex] != null) {
                goals.add(new Arrival(visits[vertex], next));
            } else if (!nearest && site != null && next <= points) {
                goals.add(new Arrival(site.cell(), next));
            }
        }

        private void recordCastle(Site site, int price) {
            if (site.castle() && price <= points && first == null) {
                first = new Arrival(site.cell(), price);
            }
        }

        private void attack(int vertex, int price, Site site) {
            if (price >= cost[vertex] || graph.cost(profile, vertex) == 0) {
                return;
            }
            cost[vertex] = price;
            if (nearest) {
                // Каждый штурм стоит два очка. Первый сосед цели уже имеет минимальную цену подхода.
                recordCastle(site, price);
                return;
            }
            if (price <= points || campaign && site.castle()) {
                goals.add(new Arrival(site.cell(), price));
                if (site.castle()) {
                    opponent |= site.owner() instanceof Side;
                    towns++;
                    if (towns == CASTLES) {
                        // Даём шанс найти открытый тыл за поясом нейтральных замков.
                        horizon = price + 48;
                    }
                }
            }
        }
    }
}
