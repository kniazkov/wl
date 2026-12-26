package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.core.map.Cell;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Ленивый обход составов по одной цели, с чередованием исходных стеков. */
final class TargetSearch {
    private final OffensiveTarget target;
    private final List<OffensiveGroups> stacks;
    private final List<StrikeAttempt> attempts = new ArrayList<>();
    private final long total;
    private final int layers;
    private int index;
    private int layer;

    TargetSearch(OffensiveTarget target, OffensiveCatalog catalog) {
        this.target = target;
        stacks = catalog.stacks().stream()
                .sorted(Comparator.comparingInt((OffensiveGroups stack) -> distance(stack.origin(), target.cell()))
                        .thenComparing(OffensiveGroups::origin, Cell.ROW_ORDER)).toList();
        total = stacks.stream().mapToLong(OffensiveGroups::total).sum();
        layers = stacks.stream().mapToInt(stack -> stack.groups().size()).max().orElse(0);
    }

    boolean required() {
        return target.required();
    }

    int distance() {
        return stacks.isEmpty() ? Integer.MAX_VALUE : distance(stacks.getFirst().origin(), target.cell());
    }

    boolean advance(PresumedPosition position) {
        while (!stacks.isEmpty() && layer < layers) {
            var stack = stacks.get(index);
            int offset = layer;
            index++;
            if (index == stacks.size()) {
                index = 0;
                layer++;
            }
            if (offset < stack.groups().size()) {
                // Сначала большой вариант из каждого стека, затем одиночные и смешанные составы.
                int largest = largest(stack);
                int candidate = offset == 0 ? largest : offset <= largest ? offset - 1 : offset;
                attempts.add(StrikeChecks.evaluate(position, target, stack.groups().get(candidate)));
                return true;
            }
        }
        return false;
    }

    private static int largest(OffensiveGroups stack) {
        int best = 0;
        for (int i = 1; i < stack.groups().size(); i++) {
            if (stack.groups().get(i).members().size() > stack.groups().get(best).members().size()) {
                best = i;
            }
        }
        return best;
    }

    TargetStrikes result() {
        return new TargetStrikes(target, attempts, total - attempts.size());
    }

    private static int distance(Cell first, Cell second) {
        // Это только приоритет перебора, не оценка достижимости или цена движения.
        return Math.max(Math.abs(first.x() - second.x()), Math.abs(first.y() - second.y()));
    }
}
