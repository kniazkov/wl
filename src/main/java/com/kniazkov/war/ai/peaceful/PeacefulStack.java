package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.offense.OffensiveGroup;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.core.map.Cell;
import java.util.List;

/**
 * Общие составы и ограниченные цели исходного стека, не декартово произведение.
 * @param origin исходная клетка
 * @param groups перечисленные составы в устойчивом порядке
 * @param omittedGroups неперечисленные составы (до структурной фильтрации)
 * @param targets цели этого стека
 * @param omittedTargets число не перечисленных обычных целей
 */
public record PeacefulStack(Cell origin, List<OffensiveGroup> groups, long omittedGroups,
                            List<PeacefulTarget> targets, int omittedTargets) {
    /** Фиксирует неизменяемый перечень без подмены пропуска невозможностью. */
    public PeacefulStack {
        groups = List.copyOf(groups);
        targets = List.copyOf(targets);
    }

    /**
     * Возвращает структурно допустимые составы для одной цели, не обещая достижимость.
     * @param position та же условная ветвь
     * @param target выбранная цель этого стека
     * @return подмножество перечисленных составов, подходящее по видимым ограничениям
     */
    public List<OffensiveGroup> groupsFor(PresumedPosition position, PeacefulTarget target) {
        if (!targets.contains(target)) {
            return List.of();
        }
        var support = new StructuralSupport(position);
        return groups.stream().filter(group -> support.accepts(group, target.cell())).toList();
    }
}
