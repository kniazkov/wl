package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.generation.placement.PlacementResult;
import com.kniazkov.war.generation.terrain.ForestPass;
import java.util.ArrayList;
import java.util.List;

/** Условия, которые очередная связь не должна нарушить. Проверки выполняются на временном слое дорог. */
final class Safeguards {
    private final RoadGrid grid;
    private final Travel travel;
    private final List<Pass> passes = new ArrayList<>();
    private final List<byte[]> barriers = new ArrayList<>();
    private final List<Start> starts = new ArrayList<>();
    private final int[][] walls;

    Safeguards(RoadGrid grid, PlacementResult.Ready placement) {
        this.grid = grid;
        travel = new Travel(grid);
        for (ForestPass pass : placement.terrain().passes()) {
            protect(pass);
        }
        walls = new int[placement.starts().size()][];
        var origins = grid.castles.stream().map(castle -> castle.origin()).toList();
        for (int i = 0; i < walls.length; i++) {
            walls[i] = grid.rings[origins.indexOf(placement.starts().get(i))];
        }
        for (Cell origin : placement.starts()) {
            starts.add(new Start(origin, placement.starts()));
        }
    }

    private void protect(ForestPass pass) {
        int a = grid.index(pass.first());
        int b = grid.index(pass.second());
        int center = grid.index(pass.center());
        int archer = travel.cost(a, b, grid.archer, -1);
        if (archer < travel.cost(a, b, grid.ground, -1)) {
            boolean choke = !travel.bypass(a, b, center);
            passes.add(new Pass(a, b, center, archer, choke));
            grid.building[center] = 0;
            if (choke) {
                var sides = new byte[grid.rings.length];
                mark(sides, (byte) 1);
                travel.bypass(b, a, center);
                mark(sides, (byte) -1);
                barriers.add(sides);
            }
        }
    }

    private void mark(byte[] sides, byte side) {
        for (int i = 0; i < sides.length; i++) {
            if (travel.covers(grid.rings[i])) {
                sides[i] = side;
            }
        }
    }

    // Если все доступные клетки у стен лежат по разные стороны узкого прохода, любая дорога
    // между ними в обход защищённого центра нарушит возможность перекрыть путь одним стеком.
    boolean separated(int from, int to) {
        for (byte[] sides : barriers) {
            if (sides[from] * sides[to] < 0) {
                return true;
            }
        }
        return false;
    }

    boolean safe(List<Integer> change, boolean newBridge) {
        for (Pass pass : passes) {
            if (!preserved(pass, change, newBridge)) {
                return false;
            }
        }
        for (Start start : starts) {
            if (!start.safe(change)) {
                return false;
            }
        }
        return true;
    }

    private boolean preserved(Pass pass, List<Integer> change, boolean newBridge) {
        int a = pass.first();
        int b = pass.second();
        if (newBridge && pass.choke() && travel.bypass(a, b, pass.center())) {
            return false;
        }
        // Любой шаг стоит хотя бы одно очко. Дальний участок не может удешевить обход до цены лучника.
        return !near(a, change, pass.limit())
                || travel.cost(a, b, grid.archer, -1) < travel.cost(a, b, grid.ground, -1);
    }

    private boolean near(int origin, List<Integer> change, int radius) {
        int x = origin % grid.stride;
        int y = origin / grid.stride;
        for (int tile : change) {
            if (Math.abs(tile % grid.stride - x) <= radius && Math.abs(tile / grid.stride - y) <= radius) {
                return true;
            }
        }
        return false;
    }

    private record Pass(int first, int second, int center, int limit, boolean choke) {
    }

    private final class Start {
        private final int[] square;
        private final boolean close;
        private final int cavalry;
        private final int flyers;

        Start(Cell origin, List<Cell> all) {
            square = grid.square(origin);
            close = all.stream().anyMatch(c -> !origin.equals(c)
                    && Math.max(Math.abs(origin.x() - c.x()), Math.abs(origin.y() - c.y())) <= 42);
            cavalry = close ? travel.nearby(square, walls, grid.ground, 20) : 0;
            flyers = close ? travel.nearby(square, walls, grid.flight, 16) : 0;
        }

        boolean safe(List<Integer> change) {
            if (near(square[0], change, 11) && travel.earlyRuins(square)) {
                return false;
            }
            if (!close || !near(square[0], change, 41)) {
                return true;
            }
            // Сравниваем с исходной расстановкой. Окончательные старты зависят ещё и от гарнизонов.
            return (travel.nearby(square, walls, grid.ground, 20) & ~cavalry) == 0
                    && (travel.nearby(square, walls, grid.flight, 16) & ~flyers) == 0;
        }
    }
}
