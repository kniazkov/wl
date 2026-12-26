package com.kniazkov.war.ai.distance;

import com.kniazkov.war.ai.distance.TacticalRoutes.Arrival;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.core.turn.Computation;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/** Маршруты одного отряда. Условный прорыв не открывает клетку для обычного движения. */
public final class CampaignRoutes {
    private final MovementGraph graph;
    private final TacticalSites sites;
    private final Party party;
    private final List<Arrival> goals;
    private final IntBuffer direct;
    private final int boundary;

    CampaignRoutes(MovementGraph graph, TacticalSites sites, Party party, List<Arrival> goals,
                   IntBuffer direct, int boundary) {
        this.graph = graph;
        this.sites = sites;
        this.party = party;
        this.goals = goals;
        this.direct = direct.asReadOnlyBuffer();
        this.boundary = boundary;
    }

    /** {@return цели без промежуточного боя} */
    public List<Arrival> goals() {
        return goals;
    }

    /**
     * Проверяет продолжение похода после победы на одной занятой клетке.
     * @param cell предполагаемый заслон
     * @return только замки, к которым появится более короткая дорога
     */
    public List<Shortcut> through(Cell cell) {
        int start = graph.vertex(cell);
        var site = sites.at(start);
        if (site == null || site.owner() == party.side() || site.castle() || sites.guarded(start)
                || direct.get(start) >= boundary) {
            return List.of();
        }
        return new Search().run(start);
    }

    /**
     * Стоимость пути в очках от начала похода, включая обе атаки.
     * @param battle цена подхода и первого боя
     * @param castle цель после прорыва и полная цена
     * @param detour цена пути без прорыва либо Integer.MAX_VALUE при отсутствии пути
     */
    public record Shortcut(int battle, Arrival castle, int detour) {
    }

    record Party(Side side, MovementProfile profile, int size) {
    }

    private record Step(int vertex, int distance) {
    }

    private final class Search {
        private final Map<Integer, Integer> shorter = new HashMap<>();
        private final PriorityQueue<Step> queue = new PriorityQueue<>(
                Comparator.comparingInt(Step::distance).thenComparingInt(Step::vertex));
        private final List<Shortcut> castles = new ArrayList<>();

        List<Shortcut> run(int start) {
            // Цена атаки уже включает занятие перевала. За рельеф второй раз не платим.
            queue.add(new Step(start, direct.get(start)));
            while (!queue.isEmpty() && castles.size() < TacticalRoutes.CASTLES) {
                Computation.checkpoint();
                var current = queue.remove();
                int vertex = current.vertex();
                if (current.distance() > shorter.getOrDefault(vertex, direct.get(vertex))) {
                    continue;
                }
                for (int i = 0; i < graph.degree(vertex); i++) {
                    visit(graph.neighbor(vertex, i), current.distance(), direct.get(start));
                }
            }
            return List.copyOf(castles);
        }

        private boolean improves(int vertex, int next) {
            // Отсюда тот же остаток пути можно пройти и без боя, если обычный подход не дороже.
            return next <= boundary && next < shorter.getOrDefault(vertex, direct.get(vertex));
        }

        private void visit(int vertex, int distance, int battle) {
            int price = graph.cost(party.profile(), vertex);
            if (price == 0 || sites.guarded(vertex)) {
                return;
            }
            var site = sites.at(vertex);
            boolean enemy = site != null && site.owner() != party.side();
            int next = distance + (enemy ? 2 : price);
            if (!improves(vertex, next)) {
                return;
            }
            if (enemy) {
                if (site.castle()) {
                    shorter.put(vertex, next);
                    castles.add(new Shortcut(battle, new Arrival(site.cell(), next), direct.get(vertex)));
                }
            } else if (site == null || site.free() >= party.size()) {
                shorter.put(vertex, next);
                queue.add(new Step(vertex, next));
            }
        }
    }
}
