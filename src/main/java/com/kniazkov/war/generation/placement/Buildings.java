package com.kniazkov.war.generation.placement;

import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.generation.placement.PlacementResult.Reason;
import com.kniazkov.war.generation.placement.PlacementResult.Shortage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Совместный выбор мест под храмы и библиотеки. В первую очередь максимизируем общее число зданий. */
final class Buildings {
    record Site(int position, int temple, int library) {
        boolean forTemple() {
            return temple >= 0;
        }

        boolean forLibrary() {
            return library >= 0;
        }
    }

    private final Board board;
    private final List<Site> sites = new ArrayList<>();
    private final List<Integer> temples = new ArrayList<>();
    private final List<Integer> libraries = new ArrayList<>();

    Buildings(Board board) {
        this.board = board;
    }

    void survey(Access access) {
        for (int i = 0; i < board.steps.length; i++) {
            if (board.free(i) && access.accessible(i)) {
                int travel = access.visit(i);
                int temple = access.onFoot(i) ? templeValue(i, travel) : -1;
                int library = access.onFoot(i) ? Math.min(travel, board.size) : board.size;
                offer(new Site(i, temple, library));
            }
        }
    }

    void offer(Site site) {
        if (site.forLibrary() || site.forTemple()) {
            sites.add(site);
        }
    }

    List<Shortage> place(int wantedTemples, int wantedLibraries) {
        int foot = (int) sites.stream().filter(Site::forTemple).count();
        int knight = (int) sites.stream().filter(Site::forLibrary).count();
        int templeCount = Math.min(wantedTemples, foot);
        int libraryCount = Math.min(Math.min(wantedLibraries, knight), sites.size() - templeCount);
        var missing = new ArrayList<Shortage>();
        if (templeCount < wantedTemples) {
            missing.add(new Shortage(Type.TEMPLE, wantedTemples - templeCount, Reason.NO_ACCESS));
        }
        if (libraryCount < wantedLibraries) {
            int available = Math.min(wantedLibraries, knight);
            if (available < wantedLibraries) {
                missing.add(new Shortage(Type.LIBRARY, wantedLibraries - available, Reason.NO_ACCESS));
            }
            if (libraryCount < available) {
                missing.add(new Shortage(Type.LIBRARY, available - libraryCount, Reason.SHARED_SITES));
            }
        }
        selectTemples(templeCount, knight - libraryCount);
        for (int i = 0; i < libraryCount; i++) {
            var best = sites.stream().filter(Site::forLibrary).max(Comparator.comparingInt(this::libraryScore))
                    .orElseThrow();
            board.place(best.position(), Type.LIBRARY);
            libraries.add(best.position());
            sites.remove(best);
        }
        return List.copyOf(missing);
    }

    private void selectTemples(int count, int spare) {
        int shared = spare;
        for (int i = 0; i < count; i++) {
            boolean allowShared = shared > 0;
            var best = sites.stream().filter(Site::forTemple)
                    .filter(site -> allowShared || !site.forLibrary())
                    .max(Comparator.comparingInt(this::templeScore))
                    .orElseThrow();
            if (best.forLibrary()) {
                shared--;
            }
            board.place(best.position(), Type.TEMPLE);
            temples.add(best.position());
            sites.remove(best);
        }
    }

    private int templeValue(int position, int travel) {
        int distance = board.size;
        for (int start : board.starts) {
            distance = Math.min(distance, board.distanceToCastle(position, start));
        }
        return distance + (travel <= 24 ? board.size : 0);
    }

    private int templeScore(Site site) {
        int convenient = site.temple() >= board.size ? board.size : 0;
        int gap = separation(site, temples);
        int distance = Math.min(site.temple() - convenient, gap);
        return convenient * 2 + distance - board.crowding(site.position()) * 4;
    }

    private int libraryScore(Site site) {
        int gap = Math.min(board.size / 3, separation(site, libraries));
        return site.library() + gap - board.crowding(site.position()) * 5;
    }

    private int separation(Site site, List<Integer> others) {
        int distance = board.size;
        for (int other : others) {
            distance = Math.min(distance, board.distance(site.position(), other));
        }
        return distance;
    }
}
