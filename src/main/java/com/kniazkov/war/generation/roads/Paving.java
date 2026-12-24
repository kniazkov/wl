package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.generation.roads.Neighbors.Link;
import com.kniazkov.war.generation.roads.RoadResult.Bridge;
import java.util.ArrayList;
import java.util.List;

/** Пробная прокладка одной связи. При отмене остаются все ранее принятые участки. */
final class Paving {
    private final RoadGrid grid;
    private final RoadSearch search;
    private final Safeguards checks;
    private final List<Bridge> bridges = new ArrayList<>();

    Paving(RoadGrid grid, RoadSearch search, Safeguards checks) {
        this.grid = grid;
        this.search = search;
        this.checks = checks;
    }

    List<Bridge> bridges() {
        return List.copyOf(bridges);
    }

    boolean connect(Link link, boolean trunk) {
        if (checks.separated(link.from(), link.to())) {
            return false;
        }
        int limit = link.cost() + 12;
        var route = search.route(link.from(), link.to(), trunk ? limit : link.cost(), !trunk);
        if (route.isEmpty()) {
            return false;
        }
        if (accept(route)) {
            return true;
        }
        for (int tile : route) {
            search.avoid[tile] = !grid.roads[tile];
        }
        var bypass = search.route(link.from(), link.to(), limit, !trunk);
        for (int tile : route) {
            search.avoid[tile] = false;
        }
        return !bypass.isEmpty() && accept(bypass);
    }

    private boolean accept(List<Integer> route) {
        var change = new ArrayList<Integer>();
        var spans = new ArrayList<Bridge>();
        for (int i = 0; i < route.size(); i++) {
            int tile = route.get(i);
            if (!grid.roads[tile]) {
                if (grid.river[tile] && !grid.river[route.get(i - 1)]) {
                    spans.add(crossing(route, i));
                }
                change.add(tile);
            }
        }
        for (int tile : change) {
            grid.roads[tile] = true;
        }
        if (checks.safe(change, !spans.isEmpty())) {
            bridges.addAll(spans);
            return true;
        }
        for (int tile : change) {
            grid.roads[tile] = false;
        }
        return false;
    }

    private Bridge crossing(List<Integer> route, int index) {
        List<Cell> span = new ArrayList<>();
        int end = index;
        while (grid.river[route.get(end)]) {
            span.add(grid.cell(route.get(end)));
            end++;
        }
        return new Bridge(grid.cell(route.get(index - 1)), span, grid.cell(route.get(end)));
    }
}
