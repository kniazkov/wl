package com.kniazkov.war.ui.menu;

import com.kniazkov.war.core.view.AssessmentProgress;
import java.util.Objects;
import java.util.Optional;

/**
 * Состояние одного этапа подготовки без игровых сведений.
 * @param stage ключ локализованной надписи этапа
 * @param count известный объём работ или неопределённый ход
 * @param assessment открытые счётчики внутри одной оценки
 */
public record ProgressStatus(String stage, Optional<Count> count, Optional<AssessmentProgress> assessment) {
    /** Проверяет обязательные части состояния. */
    public ProgressStatus {
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(count, "count");
        Objects.requireNonNull(assessment, "assessment");
    }

    /**
     * Начинает этап, объём которого пока неизвестен.
     * @param stage ключ надписи
     * @return неопределённый ход работы
     */
    public static ProgressStatus unknown(String stage) {
        return new ProgressStatus(stage, Optional.empty(), Optional.empty());
    }

    /**
     * Отмечает фактически подтверждённые работы этапа.
     * @param stage ключ надписи
     * @param completed готовые работы
     * @param total общий известный объём
     * @return ход работы с числовым счётчиком
     */
    public static ProgressStatus counted(String stage, int completed, int total) {
        return new ProgressStatus(stage, Optional.of(new Count(completed, total)), Optional.empty());
    }

    /**
     * Сохраняет внешний счётчик, уточняет работу внутри текущей оценки.
     * @param progress фактические счётчики моделей и строк
     * @return новое состояние того же этапа
     */
    public ProgressStatus withAssessment(AssessmentProgress progress) {
        return new ProgressStatus(stage, count, Optional.of(progress));
    }

    /** {@return счёт после подтверждения очередной работы} */
    public ProgressStatus completed() {
        return count.map(value -> counted(stage, value.completed() + 1, value.total())).orElse(this);
    }

    /**
     * Число готовых работ, не предполагающее равенства их длительностей.
     * @param completed выполненная часть
     * @param total общий известный объём
     */
    public record Count(int completed, int total) {
        /** Проверяет границы счётчика. */
        public Count {
            if (completed < 0 || completed > total) {
                throw new IllegalArgumentException("Недопустимый ход работы");
            }
        }
    }
}
