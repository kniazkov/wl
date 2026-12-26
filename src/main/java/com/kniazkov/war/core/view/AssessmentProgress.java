package com.kniazkov.war.core.view;

import java.util.function.Consumer;

/**
 * Фактически готовая часть одной начальной оценки. Содержит только счётчики
 * открытых моделей и строк, без сведений о цвете, составе и личных свойствах.
 * @param models число полностью обработанных моделей армий
 * @param totalModels число моделей в этой оценке
 * @param fighters число готовых строк текущей модели
 * @param totalFighters число открытых строк текущей модели, ноль между моделями
 */
public record AssessmentProgress(int models, int totalModels, int fighters, int totalFighters) {
    /** Получатель по умолчанию, когда отображение хода расчёта не требуется. */
    public static final Consumer<AssessmentProgress> IGNORE = progress -> { };

    /** Проверяет границы счётчиков, включая пустую работу и полностью завершённый расчёт. */
    public AssessmentProgress {
        if (models < 0 || models > totalModels || fighters < 0 || fighters > totalFighters
                || models == totalModels && totalFighters != 0) {
            throw new IllegalArgumentException("Недопустимый ход оценки");
        }
    }
}
