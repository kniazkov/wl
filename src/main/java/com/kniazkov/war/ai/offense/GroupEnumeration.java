package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.projection.PresumedFighter;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Ограниченный структурный перебор, не использующий личные скрытые характеристики. */
final class GroupEnumeration {
    private static final Comparator<PresumedFighter> BY_REF = Comparator.comparing(PresumedFighter::reference,
            FighterRef.ORDER);
    private final Cell origin;
    private final Set<OffensiveGroup> groups = new LinkedHashSet<>();
    private final List<PresumedFighter> fighters;

    GroupEnumeration(Cell origin, List<PresumedFighter> fighters) {
        this.origin = origin;
        this.fighters = fighters.stream().sorted(BY_REF).toList();
    }

    OffensiveGroups enumerate() {
        var refs = fighters.stream().map(PresumedFighter::reference).toList();
        // Сначала каждый человек и каждая пара, включая все пары рыцаря с носителем.
        refs.forEach(ref -> add(List.of(ref)));
        pairs(refs);
        windows(refs);
        windows(ordered(Comparator.comparingInt(fighter -> fighter.model().type().movement())));
        windows(ordered(Comparator.comparingInt(fighter -> fighter.model().type().strength())));
        for (int size = 3; size <= Math.min(UnitStack.FIELD_LIMIT, refs.size()) && room(); size++) {
            combinations(refs, size, 0, new ArrayList<>());
        }
        return new OffensiveGroups(origin, List.copyOf(groups), count(refs.size()));
    }

    private List<FighterRef> ordered(Comparator<PresumedFighter> priority) {
        return fighters.stream().sorted(priority.reversed().thenComparing(BY_REF))
                .map(PresumedFighter::reference).toList();
    }

    private void pairs(List<FighterRef> refs) {
        for (int i = 0; i < refs.size(); i++) {
            for (int j = i + 1; j < refs.size() && room(); j++) {
                add(List.of(refs.get(i), refs.get(j)));
            }
        }
    }

    private void windows(List<FighterRef> refs) {
        // Циклические окна позволяют каждому бойцу попасть в большой отряд, а не
        // ограничивать выбор первыми восемью гарнизона или только сильнейшими.
        for (int size = Math.min(UnitStack.FIELD_LIMIT, refs.size()); size >= 3 && room(); size--) {
            for (int start = 0; start < refs.size() && room(); start++) {
                var members = new ArrayList<FighterRef>(size);
                for (int offset = 0; offset < size; offset++) {
                    members.add(refs.get((start + offset) % refs.size()));
                }
                add(members);
            }
        }
    }

    private void combinations(List<FighterRef> refs, int left, int start, List<FighterRef> selected) {
        if (left == 0) {
            add(selected);
            return;
        }
        for (int i = start; i <= refs.size() - left && room(); i++) {
            selected.add(refs.get(i));
            combinations(refs, left - 1, i + 1, selected);
            selected.removeLast();
        }
    }

    private boolean room() {
        return groups.size() < OffensiveCatalogPass.GROUP_LIMIT;
    }

    private void add(List<FighterRef> refs) {
        if (room()) {
            groups.add(new OffensiveGroup(origin, Set.copyOf(refs)));
        }
    }

    private static long count(int size) {
        long combinations = 1;
        long total = 0;
        for (int i = 1; i <= Math.min(size, UnitStack.FIELD_LIMIT); i++) {
            combinations = combinations * (size - i + 1) / i;
            total += combinations;
        }
        return total;
    }
}
