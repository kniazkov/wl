package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import java.util.Map;
import java.util.Set;

/**
 * Один этап будущего штурма; ход указан относительно момента отсчёта.
 * @param round когда оплачен шаг или действие
 * @param from исходное место
 * @param to цель обычного приказа
 * @param members выбранные участники
 * @param action смысл последнего шага
 * @param after остатки после оплаты
 */
public record AssaultStep(int round, Cell from, Cell to, Set<UnitId> members, Action action,
                          Map<UnitId, Integer> after) {
    /** Фиксирует состав и остатки. */
    public AssaultStep {
        members = Set.copyOf(members);
        after = Map.copyOf(after);
    }

    /** {@return обычный игровой приказ, который проходит проверки ядра} */
    public FieldCommand.MoveTo command() {
        return new FieldCommand.MoveTo(members, to);
    }
}
