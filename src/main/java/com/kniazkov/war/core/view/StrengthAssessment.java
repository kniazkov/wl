package com.kniazkov.war.core.view;

import com.kniazkov.war.core.view.strength.RoundStrength;
import java.util.Optional;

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
}
