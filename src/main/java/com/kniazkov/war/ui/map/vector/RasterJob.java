package com.kniazkov.war.ui.map.vector;

import java.util.concurrent.CancellationException;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Один фактически занятый слот; отмена не является завершением Runnable. */
final class RasterJob implements Runnable {
    private static final Logger LOG = Logger.getLogger(RasterJob.class.getName());
    private final RasterScheduler owner;
    private final long generation;
    private final BlockPosition position;
    private final RasterCache.Reservation reservation;
    private final Supplier<Result> calculation;
    private Thread worker;
    private boolean canceled;

    RasterJob(RasterScheduler owner, long generation, BlockPosition position,
              RasterCache.Reservation reservation, Supplier<Result> calculation) {
        this.owner = owner;
        this.generation = generation;
        this.position = position;
        this.reservation = reservation;
        this.calculation = calculation;
    }

    long generation() {
        return generation;
    }

    BlockPosition position() {
        return position;
    }

    RasterCache.Reservation reservation() {
        return reservation;
    }

    boolean planning() {
        return position != null && reservation == null;
    }

    boolean canceled() {
        return canceled;
    }

    void cancel() {
        canceled = true;
        if (worker != null) {
            worker.interrupt();
        }
    }

    boolean start() {
        if (canceled) {
            return false;
        }
        worker = Thread.currentThread();
        return true;
    }

    void exited() {
        worker = null;
    }

    @Override
    public void run() {
        Result result = null;
        try {
            if (owner.start(this)) {
                result = calculation.get();
            }
        } catch (CancellationException canceledWork) {
            // Штатный кооперативный выход сцены, плана или растеризации.
            LOG.finer("Подготовка фона отменена");
        } catch (RuntimeException failure) {
            LOG.log(Level.WARNING, "Не удалось подготовить фон карты", failure);
        } finally {
            // Даже отменённое вычисление возвращает резерв лишь после выхода из художника.
            owner.finished(this, result);
        }
    }

    record Result(PreparedRaster prepared, RasterPlan plan, RasterBlock block) {
    }
}
