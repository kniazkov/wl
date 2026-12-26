package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.StrengthAssessment;
import com.kniazkov.war.core.view.strength.RoundStrength;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Контролируемая альтернатива: работники после отмены ещё выполняют обязательное завершение. */
public final class BlockingAlternativeAssessment implements StrengthAssessment {
    private final CountDownLatch entered = new CountDownLatch(2);
    private final CountDownLatch stopping = new CountDownLatch(2);
    private final CountDownLatch release = new CountDownLatch(1);
    private final AtomicInteger active = new AtomicInteger();

    @Override
    public Optional<RoundStrength> assess(PlayerPosition position) {
        try (var pool = new AlternativePool(2)) {
            pool.calculate(List.of(new Cell(0, 0), new Cell(1, 0)), this::hold);
        }
        return Optional.empty();
    }

    private OptionalInt hold(Cell cell) {
        active.incrementAndGet();
        entered.countDown();
        try {
            new CountDownLatch(1).await();
        } catch (InterruptedException interrupted) {
            stopping.countDown();
            finish();
            Thread.currentThread().interrupt();
        } finally {
            active.decrementAndGet();
        }
        return OptionalInt.empty();
    }

    private void finish() {
        while (release.getCount() > 0) {
            try {
                if (!release.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Тест не завершил работника");
                }
            } catch (InterruptedException interrupted) {
                continue;
            }
        }
    }

    /** {@return все работники приступили к расчёту} */
    public boolean entered() throws InterruptedException {
        return entered.await(10, TimeUnit.SECONDS);
    }

    /** {@return оба работника получили отмену} */
    public boolean stopping() throws InterruptedException {
        return stopping.await(10, TimeUnit.SECONDS);
    }

    /** {@return число ещё выполняющихся работ} */
    public int active() {
        return active.get();
    }

    /** Позволяет прерванным работникам закончить освобождение состояния. */
    public void release() {
        release.countDown();
    }
}
