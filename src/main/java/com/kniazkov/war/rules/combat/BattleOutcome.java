package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Состояние продолжения одной возможной ветви боя.
 * @param victory исчерпана ли очередь защитников
 * @param owner владелец цели, пусто если берег остался незанятым
 * @param walls уровень оставшихся стен
 * @param survivors уцелевшие в исходном стеке или у цели, включая отступивших
 * @param casualties погибшие воины, включая потери опоры
 * @param protectedFighters воины, израсходовавшие один экземпляр «Неуязвимости»
 * @param retreats фактические места отступления спасённых защитников
 * @param eliminated выбывшая из партии сторона, её прочие войска больше не действуют
 * @param duels число проведённых поединков
 */
public record BattleOutcome(boolean victory, Optional<Owner> owner, OptionalInt walls,
                            List<PlacedFighter> survivors, List<Casualty> casualties,
                            Set<UnitId> protectedFighters, Map<UnitId, Cell> retreats,
                            Optional<Side> eliminated, int duels) {
    /** Канонический порядок по номерам позволяет объединять только равные состояния продолжения. */
    public BattleOutcome {
        survivors = List.copyOf(survivors);
        casualties = casualties.stream().sorted(Comparator.comparing(item -> item.unit().id())).toList();
        protectedFighters = Set.copyOf(protectedFighters);
        retreats = Map.copyOf(retreats);
    }
}
