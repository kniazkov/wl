package com.kniazkov.war.ai.response;

import com.kniazkov.war.core.side.Side;
import java.util.List;
import java.util.Objects;
import java.math.BigDecimal;

/**
 * Результат P14 или P15 для одного отвечающего цвета, включая пропущенные альтернативы.
 * @param actor отвечающий соперник
 * @param options канонические ответы в стабильном порядке
 */
public record ResponseForecast(Side actor, List<ResponseOption> options) {
    /** Фиксирует ответы и их оценки без сохранения игры. */
    public ResponseForecast {
        Objects.requireNonNull(actor, "actor");
        options = List.copyOf(options);
        if (options.stream().map(option -> option.candidate().plan()).distinct().count() != options.size()) {
            throw new IllegalArgumentException("Повтор канонического ответа");
        }
        var q = options.stream().map(ResponseOption::initial).reduce(BigDecimal.ZERO, ProbabilityMath::add);
        var p = options.stream().map(ResponseOption::probability).reduce(BigDecimal.ZERO, ProbabilityMath::add);
        if (!normalized(q) || !normalized(p)) {
            throw new IllegalArgumentException("Вероятности ответов не нормированы");
        }
    }

    private static boolean normalized(BigDecimal sum) {
        return sum.subtract(BigDecimal.ONE).abs().compareTo(new BigDecimal("1e-30")) <= 0;
    }

    /** {@return включённые в конечную модель ответы} */
    public List<ResponseOption> included() {
        return options.stream().filter(option -> option.status() == ResponseOption.Status.INCLUDED).toList();
    }

    /** {@return остались ли допустимые, но пропущенные из-за лимита ответы} */
    public boolean truncated() {
        return options.stream().anyMatch(option -> option.status() == ResponseOption.Status.OMITTED);
    }

    /** {@return глубина моделирования: ни один проход не вызывает прогноз следующего игрока} */
    public int depth() {
        return 1;
    }
}
