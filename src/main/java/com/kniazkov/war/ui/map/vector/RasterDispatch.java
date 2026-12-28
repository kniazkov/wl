package com.kniazkov.war.ui.map.vector;

/** Выбор очередной работы под монитором владельца, без вычисления плана или художника. */
final class RasterDispatch {
    private final RasterScheduler owner;
    private final RasterCache cache;

    RasterDispatch(RasterScheduler owner, RasterCache cache) {
        this.owner = owner;
        this.cache = cache;
    }

    boolean scheduleOne(RasterGeneration current) {
        if (current.needsScene()) {
            var generation = current;
            current.attempted(null);
            owner.submit(new RasterJob(owner, current.id(), null, null,
                    () -> new RasterJob.Result(generation.prepare(), null, null)));
            return true;
        }
        var position = current.next();
        if (position == null) {
            return false;
        }
        var plan = current.planned(position);
        return plan == null ? schedulePlan(current, position) : scheduleBlock(current, position, plan);
    }

    private boolean schedulePlan(RasterGeneration current, BlockPosition position) {
        // Только один план актуального поколения: резервирование остаётся
        // в том же порядке приоритета, даже если старые задания ещё выходят.
        if (owner.planning(current.id())) {
            return false;
        }
        var rasterizer = current.rasterizer();
        var scale = current.scale();
        long minimum = rasterizer.minimumBytes(position.column(), position.row(), scale);
        if (minimum > cache.budget()) {
            current.attempted(position);
            return true;
        }
        long occupied = current.visible(position) ? cache.reservedBytes() : cache.usedBytes();
        if (minimum > cache.budget() - occupied) {
            return false;
        }
        owner.submit(new RasterJob(owner, current.id(), position, null,
                () -> new RasterJob.Result(null, plan(rasterizer, position, scale), null)));
        return true;
    }

    private boolean scheduleBlock(RasterGeneration current, BlockPosition position, RasterPlan plan) {
        if (plan.pixelBytes() > cache.budget()) {
            current.attempted(position);
            return true;
        }
        // Соседи не вытесняют готовую видимую область ради упреждающей загрузки.
        if (!current.visible(position) && plan.pixelBytes() > cache.budget() - cache.usedBytes()) {
            return false;
        }
        var token = cache.reserve(current.key(position), plan);
        if (token.isEmpty()) {
            return false;
        }
        var rasterizer = current.rasterizer();
        var scale = current.scale();
        current.attempted(position);
        owner.submit(new RasterJob(owner, current.id(), position, token.orElseThrow(),
                () -> new RasterJob.Result(null, null, rasterizer.rasterize(plan, scale))));
        return true;
    }

    private static RasterPlan plan(BlockRasterizer rasterizer, BlockPosition position, RasterScale scale) {
        var plan = rasterizer.plan(position.column(), position.row(), scale);
        // Проверка всей суммы резерва тоже входит в вычисление работника.
        plan.pixelBytes();
        return plan;
    }
}
