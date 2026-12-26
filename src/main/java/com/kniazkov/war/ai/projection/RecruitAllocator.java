package com.kniazkov.war.ai.projection;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Выдаёт номера только адаптеру правил одной условной ветви, не настоящему сеансу. */
final class RecruitAllocator {
    private final Map<UnitId, FighterRef> identities;
    private final Map<Cell, List<PresumedFighter>> stacks;
    private final Set<Slot> slots = new HashSet<>();
    private final Side actor;
    private long last;

    RecruitAllocator(Map<UnitId, FighterRef> identities, Map<Cell, List<PresumedFighter>> stacks, Side actor) {
        this.identities = new HashMap<>(identities);
        this.stacks = stacks;
        this.actor = actor;
        // Включая погибших: их прежний номер и источник не выдаются снова.
        identities.forEach((id, ref) -> {
            last = Math.max(last, id.value());
            if (ref instanceof FighterRef.Recruited recruit) {
                reserve(recruit);
            }
        });
    }

    PresumedRoster add(List<RecruitPlacement> recruits) {
        for (var item : recruits) {
            var ref = item.reference();
            reserve(ref);
            last = Math.incrementExact(last);
            var id = new UnitId(last);
            identities.put(id, ref);
            var unit = new Unit(id, ref.type(), actor);
            var model = new PresumedFighter(ref, item.cell(), unit, FighterKnowledge.UNKNOWN);
            stacks.computeIfAbsent(item.cell(), ignored -> new ArrayList<>()).add(model);
        }
        return new PresumedRoster(identities, stacks);
    }

    private void reserve(FighterRef.Recruited ref) {
        // Разные гипотезы типа допустимы в разных ветвях, но не в одном слоте одной ветви.
        if (!slots.add(new Slot(ref.source(), ref.action(), ref.occurrence(), ref.ordinal()))) {
            throw new IllegalArgumentException("Повтор условного пополнения");
        }
    }

    private record Slot(Cell source, FighterRef.Arrival action, int occurrence, int ordinal) {
    }
}
