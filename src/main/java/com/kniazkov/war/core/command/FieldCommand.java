package com.kniazkov.war.core.command;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import java.util.Objects;
import java.util.Set;

/** Приказы на карте, доступные в свой ход. */
public sealed interface FieldCommand extends Command {
    /**
     * Увольняет всю выбранную группу.
     * @param units номера воинов одного стека
     */
    record Dismiss(Set<UnitId> units) implements FieldCommand {
        /** Запоминает состав группы. */
        public Dismiss {
            units = Selection.copy(units);
        }
    }

    /**
     * Назначает цель и начинает движение. Вид последнего шага определяет ядро.
     * @param units номера воинов одного стека
     * @param target клетка назначения
     */
    record MoveTo(Set<UnitId> units, Cell target) implements FieldCommand {
        /** Запоминает выделение и цель. */
        public MoveTo {
            units = Selection.copy(units);
            Objects.requireNonNull(target, "target");
        }
    }

    /**
     * Продолжает только одно задание без запуска общей очереди.
     * @param member любой участник задания
     */
    record Continue(UnitId member) implements FieldCommand {
        /** Проверяет наличие номера. */
        public Continue {
            Objects.requireNonNull(member, "member");
        }
    }

    /** Продолжение ранее отданных приказов. */
    enum Go implements FieldCommand {
        /** Выполнить очередь до первой необходимой остановки. */
        INSTANCE
    }
}
