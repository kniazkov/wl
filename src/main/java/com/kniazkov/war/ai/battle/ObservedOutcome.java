package com.kniazkov.war.ai.battle;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Одна возможная ветвь P10 по доступным наблюдениям.
 * @param probability точная условная вероятность
 * @param victory победа атакующего
 * @param owner владелец цели после боя
 * @param walls оставшиеся укрепления
 * @param survivors уцелевшие с доступными характеристиками и местами
 * @param casualties погибшие в том числе из-за потери опоры или отсутствия выхода
 * @param spent известные расходования «Неуязвимости»
 * @param retreats места отступивших защитников
 * @param eliminated сторона, потерявшая последний замок
 * @param duels число поединков
 */
public record ObservedOutcome(BigDecimal probability, boolean victory, Optional<Owner> owner, OptionalInt walls,
                              List<ObservedFighter> survivors, List<ObservedFighter> casualties,
                              Set<FighterRef> spent, Map<FighterRef, Cell> retreats, Optional<Side> eliminated,
                              int duels) {
    /** Фиксирует раскрытые состояния продолжения. */
    public ObservedOutcome {
        survivors = List.copyOf(survivors);
        casualties = List.copyOf(casualties);
        spent = Set.copyOf(spent);
        retreats = Map.copyOf(retreats);
    }
}
