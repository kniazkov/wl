package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.turn.Computation;
import java.util.ArrayDeque;
import java.util.Deque;

/** Ограниченное владение временными массивами P03 одной проекции P07 и её копий. */
public final class UniformWorkspacePool implements AutoCloseable {
    private final WorldMap map;
    private final int count;
    private final int capacity;
    private final int arenaLimit;
    private final Deque<UniformWorkspace> ready = new ArrayDeque<>();
    private int leased;
    private boolean closed;

    /**
     * Создаёт пустой пул именно для этой неизменяемой карты.
     * @param map карта владельца
     * @param capacity число одновременно переиспользуемых наборов, от одного до трёх
     */
    public UniformWorkspacePool(WorldMap map, int capacity) {
        this(map, capacity, UniformArena.LIMIT);
    }

    UniformWorkspacePool(WorldMap map, int capacity, int arenaLimit) {
        if (capacity < 1 || capacity > 3) {
            throw new IllegalArgumentException("Недопустимое число рабочих наборов P03");
        }
        this.map = map;
        count = Math.multiplyExact(map.size(), map.size());
        this.capacity = capacity;
        this.arenaLimit = arenaLimit;
    }

    synchronized UniformWorkspace acquire(WorldMap requested) {
        Computation.checkpoint();
        if (closed || map != requested || leased == capacity) {
            // Нет ожидания занятого набора: вызывающий выполняет обычный отдельный поиск.
            return null;
        }
        var workspace = ready.pollFirst();
        if (workspace == null) {
            workspace = new UniformWorkspace(count, arenaLimit);
        }
        leased++;
        return workspace;
    }

    void release(UniformWorkspace workspace) {
        // Очистка вне монитора, пока набор ещё принадлежит только завершившемуся запросу.
        // Отмена также проходит сюда: не ставим checkpoint внутри обязательной очистки.
        workspace.reset();
        returned(workspace);
    }

    private synchronized void returned(UniformWorkspace workspace) {
        leased--;
        if (!closed) {
            ready.addFirst(workspace);
        }
    }

    synchronized int retained() {
        return leased + ready.size();
    }

    /** Освобождает все свободные наборы; поздний возврат не возрождает закрытый пул. */
    @Override
    public synchronized void close() {
        closed = true;
        ready.clear();
    }
}
