package com.kniazkov.war.ui.map.vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.LongConsumer;

/**
 * Планировщик фона одного представления; подготовка сцены и изображений происходит вне клиента.
 * Монитор защищает только метаданные работы, никогда не вычисление или ожидание завершения.
 */
public final class RasterScheduler implements AutoCloseable {
    /** Жёсткая граница очереди приоритетных координат, дополнительные координаты остаются в спросе. */
    public static final int MAX_PENDING = 64;
    private static final int MAX_WORKERS = 2;
    private final RasterCache cache;
    private final ExecutorService executor;
    private final List<RasterJob> active = new ArrayList<>();
    private LongConsumer listener;
    private RasterGeneration current;
    private long sequence;
    private boolean closed;

    /**
     * Создаёт два лениво запускаемых работника. Уведомление выполняется в рабочем потоке,
     * под коротким монитором: обработчик должен только поставить неблокирующее сообщение клиенту.
     * @param budget общий байтовый предел готовых и рабочих растров
     * @param listener уведомление об изменении поколения, проверяемое при последующей доставке
     */
    public RasterScheduler(long budget, LongConsumer listener) {
        this.listener = Objects.requireNonNull(listener, "listener");
        cache = new RasterCache(budget);
        executor = new ThreadPoolExecutor(MAX_WORKERS, MAX_WORKERS, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(MAX_WORKERS), Thread.ofPlatform()
                        .daemon(true).name("wl-raster-", 0).factory());
    }

    /**
     * Меняет карту, оформление или масштаб; не ждёт старую работу.
     * @param source идентичность карты и фабрика её сцены
     * @param variant вариант рисунка
     * @param scale фактический масштаб
     * @return идентификатор поколения
     */
    public synchronized long configure(RasterSource source, String variant, RasterScale scale) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(scale, "scale");
        if (closed || Objects.requireNonNull(variant, "variant").isBlank()) {
            throw new IllegalStateException("Недоступная конфигурация");
        }
        boolean same = current != null && current.sameSource(source, variant);
        if (same && current.sameScale(scale)) {
            return current.id();
        }
        var prepared = same ? current.prepared() : null;
        clear();
        sequence = Math.incrementExact(sequence);
        current = new RasterGeneration(sequence, source, variant, scale, prepared);
        return sequence;
    }

    /**
     * Обновляет спрос кадра; одинаковый кадр не перезапускает ошибки или завершённые работы.
     * @param generation актуальное поколение клиента
     * @param demand видимые и соседние блоки в порядке приоритета
     */
    public synchronized void request(long generation, RasterDemand demand) {
        if (current(generation) && current.demand(Objects.requireNonNull(demand, "demand"))) {
            for (var job : active) {
                if (!job.canceled() && job.generation() == generation) {
                    if (current.wants(job.position())) {
                        current.attempted(job.position());
                    } else {
                        cancel(job);
                    }
                }
            }
            pump();
        }
    }

    private void pump() {
        if (current == null) {
            return;
        }
        current.refill(cache, MAX_PENDING);
        while (active.size() < MAX_WORKERS && scheduleOne()) {
            current.refill(cache, MAX_PENDING);
        }
    }

    private boolean scheduleOne() {
        if (current.needsScene()) {
            var generation = current;
            current.attempted(null);
            submit(new RasterJob(this, current.id(), null, null,
                    () -> new RasterJob.Result(generation.prepare(), null)));
            return true;
        }
        var position = current.next();
        if (position == null) {
            return false;
        }
        return scheduleBlock(position);
    }

    private boolean scheduleBlock(BlockPosition position) {
        var plan = current.plan(position);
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
        submit(new RasterJob(this, current.id(), position, token.orElseThrow(),
                () -> new RasterJob.Result(null, rasterizer.rasterize(position.column(), position.row(), scale))));
        return true;
    }

    private void submit(RasterJob job) {
        // Не более двух submitted включая ещё не начатые задачи; отмену тоже ждём через finally.
        active.add(job);
        try {
            executor.execute(job);
        } catch (RuntimeException failure) {
            active.remove(job);
            cache.abort(job.reservation());
            throw failure;
        }
    }

    synchronized boolean start(RasterJob job) {
        return job.start();
    }

    synchronized void finished(RasterJob job, RasterJob.Result result) {
        job.exited();
        boolean valid = current(job.generation()) && !job.canceled();
        try {
            publish(job, result, valid);
            if (valid) {
                listener.accept(job.generation());
            }
        } finally {
            if (job.reservation() != null) {
                cache.abort(job.reservation());
            }
            active.remove(job);
            pump();
        }
    }

    private void publish(RasterJob job, RasterJob.Result result, boolean valid) {
        if (valid && result != null) {
            if (job.position() == null) {
                current.prepared(result.prepared());
            } else {
                cache.complete(job.reservation(), result.block());
            }
        }
    }

    private void cancel(RasterJob job) {
        if (job.reservation() != null) {
            cache.cancel(job.reservation());
        }
        job.cancel();
    }

    /**
     * Доступ только к готовому изображению, без ожидания.
     * @param generation поколение клиента
     * @param position координаты блока
     * @return готовый блок либо пусто
     */
    public synchronized Optional<RasterBlock> find(long generation, BlockPosition position) {
        if (!current(generation) || current.prepared() == null) {
            return Optional.empty();
        }
        return cache.find(current.key(position));
    }

    /**
     * Проверяет действительность отложенного сообщения.
     * @param generation идентификатор
     * @return активно ли поколение
     */
    public synchronized boolean current(long generation) {
        return current != null && current.id() == generation;
    }

    /** Закрывает текущую карту, сохраняя работники для следующего открытия. */
    public synchronized void clear() {
        current = null;
        cache.invalidate();
        active.forEach(this::cancel);
    }

    /** Завершает представление, не ожидая выхода даже игнорирующего прерывание работника. */
    @Override
    public synchronized void close() {
        if (!closed) {
            closed = true;
            clear();
            listener = null;
            executor.shutdown();
        }
    }

    /** {@return активные слоты, включая отменённую работу} */
    public synchronized int activeCount() {
        return active.size();
    }

    /** {@return число приоритетных ожидающих координат} */
    public synchronized int pendingCount() {
        return current == null ? 0 : current.pendingCount();
    }

    /** {@return общий текущий объём учтённой памяти} */
    public long usedBytes() {
        return cache.usedBytes();
    }

    /** {@return объём живых рабочих резервов} */
    public long reservedBytes() {
        return cache.reservedBytes();
    }

    /** {@return завершены ли все работники после закрытия} */
    public boolean terminated() {
        return executor.isTerminated();
    }
}
