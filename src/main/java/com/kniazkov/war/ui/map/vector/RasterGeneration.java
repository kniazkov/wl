package com.kniazkov.war.ui.map.vector;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Состояние актуального поколения, доступ только под монитором планировщика. */
final class RasterGeneration {
    private final long id;
    private final RasterSource source;
    private final String variant;
    private final RasterScale scale;
    private final Set<BlockPosition> attempted = new HashSet<>();
    private final Map<BlockPosition, RasterPlan> plans = new HashMap<>();
    private final ArrayDeque<BlockPosition> pending = new ArrayDeque<>();
    private RasterDemand demand = RasterDemand.EMPTY;
    private PreparedRaster prepared;
    private BlockRasterizer rasterizer;
    private boolean sceneAttempted;

    RasterGeneration(long id, RasterSource source, String variant, RasterScale scale, PreparedRaster prepared) {
        this.id = id;
        this.source = source;
        this.variant = variant;
        this.scale = scale;
        if (prepared != null) {
            prepared(prepared);
        }
    }

    long id() {
        return id;
    }

    boolean sameSource(RasterSource next, String style) {
        return source == next && variant.equals(style);
    }

    boolean sameScale(RasterScale next) {
        return scale.equals(next);
    }

    PreparedRaster prepared() {
        return prepared;
    }

    void prepared(PreparedRaster result) {
        prepared = result;
        rasterizer = result.rasterizer();
    }

    boolean demand(RasterDemand next) {
        next.validate(source.size());
        if (demand.equals(next)) {
            return false;
        }
        demand = next;
        attempted.clear();
        plans.clear();
        sceneAttempted = false;
        pending.clear();
        return true;
    }

    boolean wants(BlockPosition position) {
        return position == null ? !demand.equals(RasterDemand.EMPTY) : demand.contains(position);
    }

    boolean visible(BlockPosition position) {
        return demand.visible().contains(position);
    }

    void attempted(BlockPosition position) {
        if (position == null) {
            sceneAttempted = true;
        } else {
            attempted.add(position);
            plans.remove(position);
            pending.remove(position);
        }
    }

    boolean needsScene() {
        return prepared == null && !sceneAttempted && wants(null);
    }

    PreparedRaster prepare() {
        return source.prepare(variant);
    }

    RasterKey key(BlockPosition position) {
        return new RasterKey(prepared.scene(), variant, scale, position.column(), position.row());
    }

    RasterPlan planned(BlockPosition position) {
        return plans.get(position);
    }

    void planned(BlockPosition position, RasterPlan plan) {
        plans.put(position, plan);
    }

    BlockRasterizer rasterizer() {
        return rasterizer;
    }

    RasterScale scale() {
        return scale;
    }

    void refill(RasterCache cache, int limit) {
        pending.clear();
        if (prepared != null) {
            for (var position : demand.ordered()) {
                if (pending.size() >= limit) {
                    break;
                }
                if (!attempted.contains(position)) {
                    if (cache.find(key(position)).isPresent()) {
                        attempted.add(position);
                    } else {
                        pending.addLast(position);
                    }
                }
            }
        }
    }

    BlockPosition next() {
        return pending.peekFirst();
    }

    int pendingCount() {
        return pending.size();
    }
}
