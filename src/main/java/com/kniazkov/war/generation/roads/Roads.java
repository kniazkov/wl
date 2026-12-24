package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.generation.placement.PlacementResult;
import com.kniazkov.war.generation.roads.Neighbors.Link;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/** Местные дороги и редкие тракты. Желаемые размеры групп уступают ограничениям местности. */
final class Roads {
    private final PlacementResult.Ready placement;
    private final RandomGenerator random;
    private final RoadGrid grid;
    private final Neighbors neighbors;
    private final Paving paving;
    private final int[] membership;
    private final List<List<Cell>> groups = new ArrayList<>();

    Roads(PlacementResult.Ready placement, RandomGenerator random) {
        this.placement = placement;
        this.random = random;
        grid = new RoadGrid(placement.map());
        var checks = new Safeguards(grid, placement);
        var search = new RoadSearch(grid, random);
        neighbors = new Neighbors(grid, search, random);
        paving = new Paving(grid, search, checks);
        membership = new int[grid.castles.size()];
    }

    RoadResult.Ready build() {
        local();
        var network = new Network(grid, membership, groups.size());
        while (network.trunks() < groups.size() / 2) {
            if (connect(0, network) == null) {
                break;
            }
            network = new Network(grid, membership, groups.size());
        }
        return new RoadResult.Ready(placement, grid.snapshot(), groups,
                network.isolated(), network.trunks(), paving.bridges());
    }

    private void local() {
        int remaining = membership.length - (membership.length + 2) / 4;
        while (remaining >= 2) {
            var pair = connect(0, null);
            if (pair == null) {
                break;
            }
            int size = drawSize(remaining, random);
            List<Cell> group = new ArrayList<>();
            groups.add(group);
            add(group, pair.from());
            add(group, pair.to());
            while (group.size() < size) {
                var next = connect(groups.size(), null);
                if (next == null) {
                    break;
                }
                add(group, next.to());
            }
            remaining -= group.size();
        }
    }

    private void add(List<Cell> group, int castle) {
        membership[castle] = groups.size();
        group.add(grid.castles.get(castle).origin());
    }

    private Link connect(int group, Network network) {
        var link = neighbors.nearest(membership, group, network);
        while (link != null && !paving.connect(link, network != null)) {
            neighbors.reject(link);
            link = neighbors.nearest(membership, group, network);
        }
        return link;
    }

    static int drawSize(int remaining, RandomGenerator random) {
        List<Integer> choices = new ArrayList<>();
        for (int size = 2; size <= 4 && size <= remaining; size++) {
            if (remaining - size != 1) {
                choices.add(size);
            }
        }
        return choices.get(random.nextInt(choices.size()));
    }
}
