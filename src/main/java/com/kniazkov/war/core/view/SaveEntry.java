package com.kniazkov.war.core.view;

import com.kniazkov.war.core.side.Side;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Одна строка списка партий без приказов, сведений об ИИ и содержимого карты.
 * @param number постоянный номер партии
 * @param status возможность продолжения
 * @param application версия записавшего приложения, если удалось прочитать
 * @param details проверенные общедоступные сведения
 */
public record SaveEntry(long number, Status status, Optional<String> application, Optional<Details> details) {
    /** Результат проверки записи перед показом списка. */
    public enum Status {
        /** Запись доступна для открытия. */
        READY,
        /** Требуется другая версия игры. */
        UNSUPPORTED,
        /** Нельзя прочитать или связать файлы одной партии. */
        DAMAGED
    }

    /** Этап в списке партий с ограниченной детализацией. */
    public enum Stage {
        /** Общие действия между ходами. */
        ROUND_START,
        /** Ход указанного цвета. */
        TURN,
        /** Незакрытый итог или выбор наблюдения. */
        RESULT,
        /** Человек наблюдает за соперниками. */
        OBSERVING
    }

    /**
     * Данные для продолжения, время переводится в местный часовой пояс при показе.
     * @param sequence номер сохранения с единицы
     * @param saved время записи
     * @param human цвет человека, пусто в партии одних компьютеров
     * @param size сторона квадратной карты
     * @param round номер раунда
     * @param stage этап партии
     * @param active цвет текущего хода только на этапе хода
     */
    public record Details(long sequence, Instant saved, Optional<Side> human, int size, int round,
                          Stage stage, Optional<Side> active) {
        /** Проверяет наличие цвета только для хода. */
        public Details {
            Objects.requireNonNull(human, "human");
            Objects.requireNonNull(saved, "saved");
            Objects.requireNonNull(stage, "stage");
            if (sequence < 1 || round < 1 || active.isPresent() != (stage == Stage.TURN)) {
                throw new IllegalArgumentException("Неверные сведения о продолжении");
            }
        }
    }

    /** Проверяет согласованность полей списка. */
    public SaveEntry {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(application, "application");
        if (number < 1 || details.isPresent() != (status == Status.READY)) {
            throw new IllegalArgumentException("Неверная строка списка партий");
        }
    }
}
