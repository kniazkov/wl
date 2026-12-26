package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.IndexedGeometry;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Испытательная проекция, способная прервать поиск уже после записи меток. */
final class WorkspaceTestBoard implements RouteBoard {
    private final WorldMap map;
    private final UniformWorkspacePool pool;
    private final Set<Cell> blocked;
    private final Runnable onSearch;
    private final AtomicInteger queries = new AtomicInteger();

    WorkspaceTestBoard(WorldMap map, UniformWorkspacePool pool, Set<Cell> blocked, Runnable onSearch) {
        this.map = map;
        this.pool = pool;
        this.blocked = blocked;
        this.onSearch = onSearch;
    }

    @Override
    public WorldMap map() {
        return map;
    }

    @Override
    public Optional<IndexedGeometry> canonicalGeometry() {
        return map.indexedGeometry();
    }

    @Override
    public Optional<UniformWorkspacePool> uniformWorkspaces() {
        return Optional.ofNullable(pool);
    }

    @Override
    public UnitCatalog catalog() {
        return UnitCatalog.V1;
    }

    @Override
    public boolean library(Side side) {
        return false;
    }

    @Override
    public boolean bagPresent(Cell cell) {
        return false;
    }

    @Override
    public boolean guarded(Cell cell) {
        return false;
    }


    @Override
    public boolean hostile(Cell cell, Side side) {
        if (queries.incrementAndGet() == 24) {
            onSearch.run();
        }
        return blocked.contains(cell);
    }

    int queries() {
        return queries.get();
    }

    @Override
    public List<Unit> units(Cell cell) {
        return List.of();
    }

}
