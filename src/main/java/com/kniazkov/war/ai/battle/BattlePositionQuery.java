package com.kniazkov.war.ai.battle;

import com.kniazkov.war.ai.defense.Garrison;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import java.util.Optional;
import java.util.Set;

/**
 * P10 для одного известного или подготовленного удара.
 * @param graph снимок одного наблюдателя
 * @param attacker цвет атакующих
 * @param origin место подготовленного отряда
 * @param selected конкретные участники атаки
 * @param target клетка цели
 * @param garrison для замка — вариант защитников P09; для поля отсутствует
 */
public record BattlePositionQuery(PositionGraph graph, Side attacker, Cell origin, Set<FighterRef> selected,
                                  Cell target, Optional<Garrison> garrison) {
    /** Фиксирует состав и проверяет принадлежность результата P09 цели. */
    public BattlePositionQuery {
        selected = Set.copyOf(selected);
        if (garrison.isPresent() && (!garrison.orElseThrow().deadline().castle().equals(target)
                || garrison.orElseThrow().deadline().attack().side() != attacker)) {
            throw new IllegalArgumentException("Вариант P09 относится к другой атаке");
        }
    }
}
