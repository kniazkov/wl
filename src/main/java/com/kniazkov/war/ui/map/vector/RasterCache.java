package com.kniazkov.war.ui.map.vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Общий байтовый LRU готовых изображений и живых вычислений.
 * Методы атомарны, но выделение и рисование буферов всегда вне монитора.
 * Бюджет ограничивает полезную нагрузку растров; заголовки Java и векторная геометрия не входят в него.
 * Читающий использует изображение только для текущего кадра, не сохраняет свою копию кэша.
 */
public final class RasterCache {
    /** 128 МиБ, в том числе два максимальных рабочих растра (менее 28 МиБ каждый при 200%). */
    public static final long DEFAULT_BUDGET = 128L * 1024 * 1024;

    private final long budget;
    private final Map<RasterKey, RasterBlock> ready = new LinkedHashMap<>(16, 0.75f, true);
    private final Map<RasterKey, Reservation> current = new HashMap<>();
    private final Set<Reservation> workers = new HashSet<>();
    private long readyBytes;
    private long reservedBytes;

    /**
     * Создаёт пустой кэш с общим пределом рабочих и готовых буферов.
     * @param budget суммарный положительный предел полезных байтов изображений
     */
    public RasterCache(long budget) {
        if (budget <= 0) {
            throw new IllegalArgumentException("Нужен положительный бюджет");
        }
        this.budget = budget;
    }

    /**
     * Возвращает уже готовый блок, не запускает расчёта и обновляет порядок LRU.
     * @param key ключ
     * @return доступный результат
     */
    public synchronized Optional<RasterBlock> find(RasterKey key) {
        return Optional.ofNullable(ready.get(Objects.requireNonNull(key, "key")));
    }

    /**
     * Резервирует оба буфера ДО любых выделений растеризатором.
     * @param key ключ нового вычисления
     * @param plan фактический план растеризации
     * @return исключительное владение резервом либо отказ без вытеснения при нехватке рабочего бюджета
     */
    public synchronized Optional<Reservation> reserve(RasterKey key, RasterPlan plan) {
        long bytes = plannedBytes(key, plan);
        if (ready.containsKey(key) || current.containsKey(key) || bytes > budget - reservedBytes) {
            return Optional.empty();
        }
        evict(bytes);
        var token = new Reservation(key, bytes);
        workers.add(token);
        current.put(key, token);
        reservedBytes += bytes;
        return Optional.of(token);
    }

    private static long plannedBytes(RasterKey key, RasterPlan plan) {
        var inner = Objects.requireNonNull(key, "key").bounds();
        var outer = Objects.requireNonNull(plan, "plan").padded();
        if (!inner.equals(plan.interior()) || outer.left() > inner.left() || outer.top() > inner.top()
                || outer.right() < inner.right() || outer.bottom() < inner.bottom()) {
            throw new IllegalArgumentException("План не соответствует ключу");
        }
        return plan.pixelBytes();
    }

    private void evict(long bytes) {
        var iterator = ready.entrySet().iterator();
        while (readyBytes > budget - reservedBytes - bytes) {
            var entry = iterator.next();
            readyBytes -= entry.getValue().bounds().bytes();
            iterator.remove();
        }
    }

    /**
     * Лишает токен права публикации, но не освобождает память продолжающегося вычисления.
     * @param token отменяемый резерв
     */
    public synchronized void cancel(Reservation token) {
        if (workers.contains(token)) {
            current.remove(token.key, token);
        }
    }

    /**
     * Атомарно переносит рабочий резерв в готовый блок, только после завершения вычисления.
     * При ошибке проверки результата резерв также освобождается. Изображение после передачи неизменно.
     * @param token резерв фактически завершённой работы
     * @param block самостоятельный готовый буфер
     * @return опубликован ли результат (false при отмене или повторном завершении)
     */
    public synchronized boolean complete(Reservation token, RasterBlock block) {
        if (!workers.contains(token)) {
            return false;
        }
        boolean publish = current.get(token.key) == token;
        try {
            if (!publish) {
                return false;
            }
            long bytes = checkedBytes(token, block);
            ready.put(token.key, block);
            readyBytes += bytes;
            return true;
        } finally {
            release(token);
        }
    }

    private static long checkedBytes(Reservation token, RasterBlock block) {
        Objects.requireNonNull(block, "block");
        if (!token.key.scale().equals(block.scale()) || !token.key.bounds().equals(block.bounds())) {
            throw new IllegalArgumentException("Готовый блок не соответствует ключу");
        }
        long bytes = RasterBuffer.bytes(block);
        if (bytes != block.bounds().bytes() || bytes > token.bytes) {
            throw new IllegalArgumentException("Объём готового блока не соответствует резерву");
        }
        return bytes;
    }

    /**
     * Освобождает резерв после фактического выхода из вычисления без результата.
     * Повторное завершение безопасно; не вызывать только по сигналу отмены.
     * @param token завершённая работа
     */
    public synchronized void abort(Reservation token) {
        release(token);
    }

    private void release(Reservation token) {
        if (workers.remove(token)) {
            current.remove(token.key, token);
            reservedBytes -= token.bytes;
        }
    }

    /** Очищает готовые блоки и запрещает публикацию старых работ, сохраняя их фактическую стоимость. */
    public synchronized void invalidate() {
        ready.clear();
        readyBytes = 0;
        current.clear();
    }

    /** {@return суммарный предел полезных байтов} */
    public long budget() {
        return budget;
    }

    /** {@return байты готовых самостоятельных буферов} */
    public synchronized long readyBytes() {
        return readyBytes;
    }

    /** {@return байты всех незавершённых работ, включая отменяемые} */
    public synchronized long reservedBytes() {
        return reservedBytes;
    }

    /** {@return согласованная сумма учтённых байтов} */
    public synchronized long usedBytes() {
        return readyBytes + reservedBytes;
    }

    /** {@return число готовых блоков} */
    public synchronized int readyCount() {
        return ready.size();
    }

    /** {@return число живых резервов, включая отменённые} */
    public synchronized int workerCount() {
        return workers.size();
    }

    /** Неподделываемый маркер владения одним резервом; равенство только по идентичности. */
    public static final class Reservation {
        private final RasterKey key;
        private final long bytes;

        private Reservation(RasterKey key, long bytes) {
            this.key = key;
            this.bytes = bytes;
        }
    }
}
