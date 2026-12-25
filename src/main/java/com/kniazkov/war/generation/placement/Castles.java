package com.kniazkov.war.generation.placement;

import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.generation.placement.CastleSites.Island;
import com.kniazkov.war.generation.placement.CastleSites.Site;
import com.kniazkov.war.generation.placement.Districts.Share;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Выбирает замки по районам. Сначала разводит старты, затем оставляет причалы и заполняет сушу. */
final class Castles {
    private static final int CAVALRY = UnitCatalog.V1.cavalry().movement();
    private static final int FLIGHT = UnitCatalog.V1.griffin().movement();
    private final Board board;
    private final GroundTimes cavalry;
    private final CastleSites sites;
    private final boolean archipelago;
    private final List<Integer> counts;

    Castles(Board board, Geography geography) {
        this.board = board;
        cavalry = new GroundTimes(board, CAVALRY);
        sites = new CastleSites(board, geography);
        archipelago = geography == Geography.ARCHIPELAGO;
        counts = new ArrayList<>(Collections.nCopies(board.terrain.land().areas().size(), 0));
    }

    List<Integer> counts() {
        return List.copyOf(counts);
    }

    int sharedSea() {
        return counts.stream().filter(n -> n > 0).count() > 1 ? sites.sea() : 0;
    }

    boolean place(int players) {
        var main = new ArrayList<>(sites.available());
        int total = board.terrain.objects().castles();
        var islands = main.stream().filter(d -> sites.small(d.number())).sorted(byArea()).limit(4).toList();
        main.removeIf(d -> sites.small(d.number()));
        if (!sufficient(main)) {
            return false;
        }
        main.sort(byArea());
        if (main.size() > total) {
            main.subList(total, main.size()).clear();
        }
        var allocation = new Allocation(board.random);
        var areas = main.stream().map(Island::area).toList();
        int[] quotas = allocation.castles(areas, total - islands.size(), archipelago);
        int[] starts = allocation.starts(quotas, players, archipelago);
        if (starts.length == 0) {
            return false;
        }
        var districts = new Districts(allocation, sites.sea(), main.size() + islands.size() > 1);
        List<Group> groups = new ArrayList<>();
        for (int i = 0; i < main.size(); i++) {
            add(groups, districts, main.get(i), quotas[i], starts[i]);
        }
        for (var island : islands) {
            add(groups, districts, island, 1, 0);
        }
        return fill(groups);
    }

    private void add(List<Group> groups, Districts districts, Island island, int count, int starts) {
        counts.set(island.number() - 1, count);
        for (var share : districts.divide(island, count, starts)) {
            groups.add(new Group(share));
        }
    }

    private boolean sufficient(List<Island> main) {
        if (archipelago) {
            return main.size() >= 5;
        }
        for (int island = 1; island <= counts.size(); island++) {
            int id = island;
            if (!sites.small(id) && main.stream().noneMatch(d -> d.number() == id)) {
                return false;
            }
        }
        return !main.isEmpty();
    }

    private Comparator<Island> byArea() {
        return Comparator.comparingInt(Island::area).reversed();
    }

    private boolean fill(List<Group> groups) {
        Collections.shuffle(groups, board.random);
        for (var group : groups) {
            if (!group.reserveStarts()) {
                return false;
            }
        }
        for (var group : groups) {
            if (!group.harbors() && groups.size() > 1) {
                return false;
            }
        }
        for (var group : groups) {
            if (!group.complete()) {
                return false;
            }
        }
        return true;
    }

    private final class Group {
        private final List<Site> candidates;
        private int left;
        private int starts;
        private int ports;
        private int cursor;

        Group(Share share) {
            candidates = share.district().sites();
            Collections.shuffle(candidates, board.random);
            starts = share.starts();
            left = share.castles();
            ports = share.ports();
        }

        boolean reserveStarts() {
            while (starts > 0) {
                if (!take(ports == left, true)) {
                    return false;
                }
                starts--;
            }
            return true;
        }

        boolean harbors() {
            while (ports > 0 && left > 0) {
                if (!take(true, false)) {
                    return false;
                }
            }
            return ports == 0;
        }

        boolean complete() {
            while (left > 0) {
                if (!take(false, false)) {
                    return false;
                }
            }
            return true;
        }

        private boolean take(boolean shore, boolean start) {
            Site best = choose(shore, start);
            if (best == null) {
                return false;
            }
            board.place(best.position(), Type.CASTLE);
            if (start) {
                board.starts.add(best.position());
                cavalry.add(List.of(best.position()), 2 * CAVALRY);
            }
            if (ports > 0 && best.water() == sites.sea()) {
                ports--;
            }
            left--;
            return true;
        }

        // Для стартов и причалов просматриваем весь район. Для остальных берём очередную
        // случайную выборку. Если в ней тесно, продолжаем поиск вплоть до последней площадки.
        private Site choose(boolean shore, boolean start) {
            Site best = null;
            int score = -1;
            int examined = 0;
            for (int i = 0; i < candidates.size(); i++) {
                Site site = candidates.get(cursor);
                cursor = (cursor + 1) % candidates.size();
                if (shore && site.water() != sites.sea()) {
                    continue;
                }
                int value = score(site.position(), start);
                if (value > score) {
                    score = value;
                    best = site;
                }
                examined++;
                if (!start && !shore && examined >= 48 && score >= 5) {
                    break;
                }
            }
            return best;
        }
    }

    private int score(int position, boolean start) {
        int x = position % board.stride - 1;
        int y = position / board.stride - 1;
        int edge = Math.min(Math.min(x, y), board.size - 2 - Math.max(x, y));
        int distance = start ? edge * 9 + 9 : edge * 2 + 7;
        int gap = board.size;
        for (int other : board.castles) {
            gap = Math.min(gap, board.distance(position, other));
            distance = Math.min(distance, gap);
            if (distance < 2) {
                return -1;
            }
        }
        if (!start) {
            return distance;
        }
        int center = board.size / 2 - 1;
        int outward = Math.abs(x - center) + Math.abs(y - center);
        if (board.castles.isEmpty()) {
            distance = Math.min(distance, outward);
        }
        // При равном разрыве отдаём предпочтение периферии, оставляя середину для следующих стартов.
        int margin = Math.max(1, board.size / 16 - 3);
        // До дорог за два раунда летающий воин проходит FLIGHT клеток. От начала замка
        // до внешнего кольца другого замка на две клетки меньше, чем между началами.
        int safety = cavalry.near(position) ? 0 : gap <= FLIGHT + 2 ? 1 : 2;
        int rank = safety * (board.size + margin) + distance + board.random.nextInt(margin);
        return rank * board.size + outward;
    }
}
