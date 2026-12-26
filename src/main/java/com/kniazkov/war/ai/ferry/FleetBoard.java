package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.IndexedGeometry;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.Computation;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.rules.movement.MovementAllowance;
import com.kniazkov.war.rules.movement.RouteBoard;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.RouteGroup;
import com.kniazkov.war.rules.movement.RouteSchedule;
import com.kniazkov.war.rules.movement.UniformWorkspacePool;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Локальная проекция собственных стеков, чужая занятость остаётся открытым фактом P01. */
final class FleetBoard implements RouteBoard {
    private final Inspection view;
    private final RouteMemo memo;
    private final UniformWorkspacePool workspaces;
    private final FleetObstacles obstacles;
    private final Map<Cell, List<Unit>> own = new HashMap<>();

    FleetBoard(Inspection view) {
        this(view, false);
    }

    FleetBoard(Inspection view, boolean reuse) {
        this(view, reuse ? 1 : 0);
    }

    FleetBoard(Inspection view, int capacity) {
        this.view = view;
        memo = capacity > 0 ? new RouteMemo() : null;
        // На большой карте замеры показали выигрыш, на меньших он не подтвердился.
        // Сохраняем там обычное выделение массивов и независимый кеш маршрутов.
        workspaces = capacity > 0 && view.map().size() == MapOptions.Size.LARGE.length()
                ? new UniformWorkspacePool(view.map(), capacity) : null;
        obstacles = workspaces == null ? null : view.map().indexedGeometry()
                .map(geometry -> new FleetObstacles(view, geometry)).orElse(null);
        for (var cell : view.ownStackCells()) {
            own.put(cell, view.ownStack(cell).orElseThrow().units());
        }
    }

    private FleetBoard(FleetBoard source) {
        view = source.view;
        memo = source.memo;
        workspaces = source.workspaces;
        // Копии меняют только own; публичный осмотр и его индекс остаются неизменными.
        obstacles = source.obstacles;
        own.putAll(source.own);
    }

    FleetBoard copy() {
        return new FleetBoard(this);
    }

    @Override
    public WorldMap map() {
        return view.map();
    }

    @Override
    public Optional<IndexedGeometry> canonicalGeometry() {
        // Проекция меняет только собственные стеки: site и castle задаёт неизменяемая карта.
        return view.map().indexedGeometry();
    }

    @Override
    public Optional<UniformWorkspacePool> uniformWorkspaces() {
        return Optional.ofNullable(workspaces);
    }

    @Override
    public UnitCatalog catalog() {
        return UnitCatalog.V1;
    }

    @Override
    public boolean library(Side side) {
        return side == view.observer() && view.libraryAccess();
    }

    @Override
    public boolean bagPresent(Cell cell) {
        return view.bag(cell) != BagInspectionView.ABSENT;
    }

    @Override
    public boolean guarded(Cell cell) {
        return obstacles == null ? view.ruins(cell).filter(ruins -> ruins != RuinsInspectionView.TAKEN).isPresent()
                : obstacles.guarded(view, cell);
    }

    @Override
    public boolean hostile(Cell cell, Side side) {
        return obstacles == null ? view.ownerAt(cell).filter(owner -> owner != side).isPresent()
                : obstacles.hostile(view, cell, side);
    }

    @Override
    public List<Unit> units(Cell cell) {
        return own.getOrDefault(site(cell), List.of());
    }

    Optional<FleetObstacles> obstacleIndex() {
        return Optional.ofNullable(obstacles);
    }

    List<Cell> cells() {
        return own.entrySet().stream().filter(entry -> !entry.getValue().isEmpty())
                .map(Map.Entry::getKey).sorted(Cell.ROW_ORDER).toList();
    }

    Side side() {
        return view.observer();
    }

    Optional<Cell> location(UnitId id) {
        return own.entrySet().stream().filter(entry -> entry.getValue().stream().anyMatch(unit -> unit.id().equals(id)))
                .map(Map.Entry::getKey).findFirst();
    }

    Unit unit(UnitId id) {
        return units(location(id).orElseThrow()).stream().filter(unit -> unit.id().equals(id))
                .findFirst().orElseThrow();
    }

    /** И P04, и P05/P06 уточняют состав перед каждым шагом общей процедурой P03. */
    RouteForecast route(Set<UnitId> ids, Cell target) {
        if (memo == null) {
            return forecast(ids, target);
        }
        Computation.checkpoint();
        var key = new RouteMemo.Key(own, ids, target);
        return memo.calculate(key, () -> forecast(ids, target));
    }

    void discardMemo() {
        if (memo != null) {
            memo.discard();
        }
        if (workspaces != null) {
            workspaces.close();
        }
        if (obstacles != null) {
            obstacles.discard();
        }
    }

    private RouteForecast forecast(Set<UnitId> ids, Cell target) {
        var from = location(ids.stream().min(UnitId::compareTo).orElseThrow());
        if (from.isEmpty()) {
            return RouteForecast.unreachable();
        }
        var units = units(from.orElseThrow()).stream().filter(unit -> ids.contains(unit.id())).toList();
        if (units.size() != ids.size()) {
            return RouteForecast.unreachable();
        }
        return new RouteSchedule(new RouteGroup(this, side(), from.orElseThrow(), units))
                .forecast(target, List.of());
    }

    void move(Cell from, Cell to, Set<UnitId> ids, Map<UnitId, Integer> remaining) {
        var arriving = units(from).stream().filter(unit -> ids.contains(unit.id()))
                .map(unit -> unit.withRemainingMovement(remaining.get(unit.id()))).toList();
        var left = units(from).stream().filter(unit -> !ids.contains(unit.id())).toList();
        own.put(from, left);
        var combined = new ArrayList<>(units(to));
        combined.addAll(arriving);
        own.put(to, List.copyOf(combined));
    }

    void refresh() {
        // В прогнозе нет новых выплат, найма и чужих действий. Каждый фактический ход перепроверяется.
        own.replaceAll((cell, units) -> {
            boolean doubled = MovementAllowance.doubled(units);
            return units.stream().map(unit -> unit.withRemainingMovement(MovementAllowance.full(unit, doubled)))
                    .toList();
        });
    }
}
