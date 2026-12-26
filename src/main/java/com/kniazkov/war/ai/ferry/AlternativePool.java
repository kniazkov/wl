package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.turn.Computation;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/** Ограниченный исполнитель независимых целей P07 одной оценки; не разделяется между оценками. */
public final class AlternativePool implements AutoCloseable {
    private static final long WORKER_RAM = 384L * 1024 * 1024;
    private final int workers;
    private final ExecutorService executor;

    AlternativePool(int workers) {
        if (workers < 1 || workers > 3) {
            throw new IllegalArgumentException("Недопустимое число работников P07");
        }
        this.workers = workers;
        executor = workers == 1 ? null : Executors.newFixedThreadPool(workers,
                Thread.ofPlatform().name("wl-p07-alternative-", 0).factory());
    }

    /**
     * Выбирает консервативную ёмкость вычислений для новой начальной оценки.
     * На малой карте и при недостатке памяти или процессоров расчёт остаётся последовательным.
     * @param mapSize размер неизменяемой карты
     * @return отдельный исполнитель, который нужно закрыть после оценки
     */
    public static AlternativePool forAssessment(int mapSize) {
        var runtime = Runtime.getRuntime();
        return new AlternativePool(capacity(mapSize, runtime.availableProcessors(), runtime.maxMemory()));
    }

    static int capacity(int size, int processors, long heap) {
        if (size <= 64) {
            return 1;
        }
        return (int) Math.max(1, Math.min(3, Math.min(processors - 1, heap / WORKER_RAM)));
    }

    int workers() {
        return workers;
    }

    boolean parallel() {
        return executor != null;
    }

    List<OptionalInt> calculate(List<Cell> targets, Function<Cell, OptionalInt> search) {
        if (!parallel() || targets.size() < 2) {
            return targets.stream().map(target -> checked(search, target)).toList();
        }
        return calculateParallel(targets, search);
    }

    // Future добавляет обёртку ожидания; намеренно сохраняем исходный объект сбоя и его стек.
    @SuppressWarnings("PMD.PreserveStackTrace")
    private List<OptionalInt> calculateParallel(List<Cell> targets, Function<Cell, OptionalInt> search) {
        var pending = new HashSet<Future<Result>>();
        try {
            return parallel(targets, search, pending);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            cancel(pending);
            var failure = new CancellationException("Расчёт альтернатив отменён");
            failure.initCause(interrupted);
            throw failure;
        } catch (ExecutionException failure) {
            cancel(pending);
            throw propagate(failure.getCause());
        } catch (RuntimeException | Error failure) {
            cancel(pending);
            throw failure;
        }
    }

    private List<OptionalInt> parallel(List<Cell> targets, Function<Cell, OptionalInt> search,
                                       Set<Future<Result>> pending) throws InterruptedException, ExecutionException {
        var completion = new ExecutorCompletionService<Result>(executor);
        var values = new OptionalInt[targets.size()];
        int next = 0;
        while (next < Math.min(workers, targets.size())) {
            pending.add(submit(completion, targets, search, next++));
        }
        while (!pending.isEmpty()) {
            Computation.checkpoint();
            var finished = completion.take();
            pending.remove(finished);
            var result = finished.get();
            values[result.index()] = result.value();
            if (next < targets.size()) {
                pending.add(submit(completion, targets, search, next++));
            }
        }
        // Порядок окончания не определяет порядок результатов: возвращаем исходные индексы целей.
        return List.of(values);
    }

    private static Future<Result> submit(ExecutorCompletionService<Result> completion, List<Cell> targets,
                                         Function<Cell, OptionalInt> search, int index) {
        return completion.submit(() -> new Result(index, checked(search, targets.get(index))));
    }

    private static OptionalInt checked(Function<Cell, OptionalInt> search, Cell target) {
        Computation.checkpoint();
        var result = search.apply(target);
        Computation.checkpoint();
        return result;
    }

    private void cancel(Set<Future<Result>> pending) {
        pending.forEach(future -> future.cancel(true));
        executor.shutdownNow();
        await();
    }

    private static RuntimeException propagate(Throwable failure) {
        if (failure instanceof Error serious) {
            throw serious;
        }
        return failure instanceof RuntimeException runtime ? runtime : new IllegalStateException(failure);
    }

    /** Дожидается всех работников до передачи результата оценки на сохранение. */
    @Override
    public void close() {
        if (parallel()) {
            executor.shutdown();
            await();
        }
    }

    private void await() {
        boolean interrupted = Thread.interrupted();
        try {
            if (interrupted) {
                executor.shutdownNow();
            }
            while (!executor.isTerminated()) {
                try {
                    executor.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
                } catch (InterruptedException stopped) {
                    interrupted = true;
                    executor.shutdownNow();
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private record Result(int index, OptionalInt value) {
    }
}
