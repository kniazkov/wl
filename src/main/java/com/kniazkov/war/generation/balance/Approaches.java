package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.generation.balance.BalanceResult.Timing;
import com.kniazkov.war.generation.content.ContentResult.Variant;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Поиск от одного старта. Для другого распределения производства повторяем только новые виды пути. */
final class Approaches {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private final Board board;
    private final March march;
    private final Cell start;
    private final List<Cell> starts;
    private final Map<Pace, Visits> routes = new HashMap<>();

    Approaches(Board board, March march, Cell start, List<Cell> starts) {
        this.board = board;
        this.march = march;
        this.start = start;
        this.starts = starts;
    }

    int approach(UnitType companion) {
        int ground = forUnit(TYPES.cavalry()).nearest;
        return companion.canFly() ? Math.min(ground, forUnit(companion).nearest) : ground;
    }

    boolean earlyRuins(UnitType companion) {
        return forUnit(companion.canFly() ? companion : TYPES.knight()).early;
    }

    Map<Cell, Timing> targets(Variant variant) {
        var companion = variant.castles().get(start).spec().startingCompanion();
        var other = forUnit(companion);
        var foot = companion.canFly() ? other : forUnit(TYPES.knight());
        var result = new LinkedHashMap<Cell, Timing>();
        for (var town : board.walls.entrySet()) {
            if (!starts.contains(town.getKey())) {
                var siege = new Assaults(variant.castles().get(town.getKey()));
                for (int tile : town.getValue()) {
                    if (companion.canFly()) {
                        siege.flying(other.mounted.get(tile), other.arrivals.get(tile), companion.strength());
                    } else {
                        siege.consider(foot.arrivals.get(tile), other.arrivals.get(tile), companion.strength());
                    }
                }
                result.put(town.getKey(), siege.timing());
            }
        }
        return result;
    }

    private Visits forUnit(UnitType type) {
        var pace = new Pace(MovementProfile.of(TYPES, type), type.movement());
        return routes.computeIfAbsent(pace, this::calculate);
    }

    private Visits calculate(Pace pace) {
        int points = pace.points();
        int knight = TYPES.knight().movement();
        march.search(start, pace.profile(), points);
        int nearest = Board.NEVER;
        for (var origin : starts) {
            if (!origin.equals(start)) {
                int spent = march.earliest(board.walls.get(origin));
                if (spent != Board.NEVER) {
                    nearest = Math.min(nearest, Math.max(1, (spent + points - 1) / points));
                }
            }
        }
        boolean early = board.ruins.stream().anyMatch(ring -> march.earliest(ring) <= knight - 2);
        var result = new Visits(nearest, early);
        for (var entry : board.walls.entrySet()) {
            if (!starts.contains(entry.getKey())) {
                for (int tile : entry.getValue()) {
                    result.arrivals.put(tile, march.assaults(tile, points, points));
                    if (pace.profile() == MovementProfile.FLIGHT) {
                        result.mounted.put(tile, march.assaults(tile, points, knight));
                    }
                }
            }
        }
        return result;
    }

    private record Pace(MovementProfile profile, int points) {
    }

    private static final class Visits {
        private final int nearest;
        private final boolean early;
        private final Map<Integer, int[]> arrivals = new HashMap<>();
        private final Map<Integer, int[]> mounted = new HashMap<>();

        private Visits(int nearest, boolean early) {
            this.nearest = nearest;
            this.early = early;
        }
    }
}
