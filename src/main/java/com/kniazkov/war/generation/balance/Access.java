package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.generation.balance.BalanceResult.Failure;
import com.kniazkov.war.generation.balance.BalanceResult.Siege;
import com.kniazkov.war.generation.content.ContentResult.Castle;
import com.kniazkov.war.generation.content.ContentResult.Variant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Проверка выхода по фактическим спискам производства. Авиация не даёт права перевозить пехоту. */
final class Access {
    private final Board board;
    private final Districts districts;
    private final List<Cell> starts;
    private final Map<Cell, Castle> castles;
    private final List<List<Siege>> exits = new ArrayList<>();

    Access(Board board, Districts districts, List<Cell> starts, Variant variant) {
        this.board = board;
        this.districts = districts;
        this.starts = starts;
        castles = variant.castles();
    }

    Optional<Failure> check() {
        if (!districts.connected()) {
            return Optional.of(Failure.UNREACHABLE);
        }
        var naval = new ArrayList<Set<Integer>>();
        for (var start : starts) {
            var supply = new Supply(start);
            if (!supply.reachesAll()) {
                return Optional.of(Failure.EXIT);
            }
            naval.add(supply.byShip);
            exits.add(List.copyOf(supply.proofs));
        }
        return symmetric(naval) ? Optional.empty() : Optional.of(Failure.ONE_WAY);
    }

    List<List<Siege>> exits() {
        return List.copyOf(exits);
    }

    private boolean symmetric(List<Set<Integer>> naval) {
        for (int i = 0; i < starts.size(); i++) {
            for (int j = 0; j < i; j++) {
                boolean forward = naval.get(i).contains(districts.region(starts.get(j)));
                boolean back = naval.get(j).contains(districts.region(starts.get(i)));
                if (forward != back) {
                    return false;
                }
            }
        }
        return true;
    }

    private final class Supply {
        private final Cell origin;
        private final int home;
        private final Set<Integer> byShip = new HashSet<>();
        private final List<Siege> proofs = new ArrayList<>();
        private final boolean separate;
        private boolean flight;

        private Supply(Cell origin) {
            this.origin = origin;
            home = districts.region(origin);
            separate = !districts.all(Set.of(home));
            flight = flies(origin);
            byShip.addAll(destinations(origin));
        }

        private boolean reachesAll() {
            // Сначала проверяем выход из домашнего района. Чужой старт не служит источником транспорта.
            for (var town : board.walls.keySet()) {
                if (districts.region(town) == home && !starts.contains(town)) {
                    consider(town);
                }
            }
            // После высадки можно захватить местную верфь. Корабли не меняют водоём по суше.
            var visited = new HashSet<Integer>();
            visited.add(home);
            while (!visited.containsAll(byShip)) {
                for (var town : board.walls.keySet()) {
                    int region = districts.region(town);
                    if (!visited.contains(region) && byShip.contains(region)) {
                        extend(region);
                        visited.add(region);
                    }
                }
            }
            return flight || districts.all(visited);
        }

        private void consider(Cell town) {
            var destinations = destinations(town);
            boolean needFlight = separate && !flight && flies(town);
            if (!needFlight && byShip.containsAll(destinations)) {
                return;
            }
            var siege = new Preparation(board, origin, castles.get(origin)).prove(town, castles.get(town));
            if (siege.isPresent()) {
                proofs.add(siege.orElseThrow());
                flight |= flies(town);
                byShip.addAll(destinations);
            }
        }

        private void extend(int region) {
            for (var town : board.walls.keySet()) {
                if (districts.region(town) == region && !starts.contains(town)) {
                    byShip.addAll(destinations(town));
                    flight |= flies(town);
                }
            }
        }

        private Set<Integer> destinations(Cell town) {
            return castles.get(town).spec().products().contains(UnitCatalog.V1.ship())
                    ? districts.destinations(town) : Set.of();
        }

        private boolean flies(Cell town) {
            return castles.get(town).spec().products().stream().anyMatch(UnitType::canFly);
        }
    }
}
