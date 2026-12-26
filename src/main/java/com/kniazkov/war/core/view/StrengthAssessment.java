package com.kniazkov.war.core.view;

import com.kniazkov.war.core.view.strength.RoundStrength;
import java.util.Optional;
import java.util.function.Consumer;

/** Контракт внешнего анализатора начальной оценки; сеанс не зависит от реализации ИИ. */
@FunctionalInterface
public interface StrengthAssessment {
    /** Отсутствие подключённого анализатора означает неизвестную историю, а не нулевую силу. */
    StrengthAssessment NONE = position -> Optional.empty();

    /**
     * Оценивает доступные факты, не исполняя действий партии.
     * @param position снимок наблюдателя на этапе оценки
     * @return оценка или отсутствие результата
     */
    Optional<RoundStrength> assess(PlayerPosition position);

    /**
     * Оценивает положение и синхронно сообщает о фактически завершённых работах.
     * Старые оценщики могут не сообщать прогресс; в этом случае объём неизвестен.
     * @param position снимок наблюдателя
     * @param progress получатель только текущей операции, в вызывающем потоке
     * @return оценка или отсутствие результата
     */
    default Optional<RoundStrength> assess(PlayerPosition position, Consumer<AssessmentProgress> progress) {
        return assess(position);
    }
}
