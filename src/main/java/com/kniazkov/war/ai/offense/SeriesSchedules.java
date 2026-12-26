package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.composition.SeriesAction;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Ленивый ограниченный перебор порядков, включая повтор уцелевшего состава. */
final class SeriesSchedules {
    private final Cell target;
    private final List<Set<FighterRef>> first;
    private final OffensiveCatalog catalog;
    private List<Set<FighterRef>> groups = List.of();
    private final ArrayDeque<Prefix> successfulPairs = new ArrayDeque<>();
    private int startIndex;
    private int secondOffset;
    private boolean extend;

    SeriesSchedules(TargetStrikes strikes, OffensiveCatalog catalog) {
        target = strikes.target().cell();
        first = strikes.attempts().stream().filter(item -> item.status() == StrikeStatus.AVAILABLE)
                .map(item -> item.group().members()).distinct().toList();
        this.catalog = catalog;
    }

    Optional<SeriesAction> next() {
        if (first.isEmpty()) {
            return Optional.empty();
        }
        if (groups.isEmpty()) {
            var all = new LinkedHashSet<>(first);
            catalog.stacks().forEach(stack -> stack.groups().forEach(group -> all.add(group.members())));
            groups = List.copyOf(all);
        }
        var result = extend && secondOffset > 0 ? triple() : pair();
        extend = !extend;
        return result.isPresent() ? result : extend ? triple() : pair();
    }

    void remember(SeriesAttempt attempt) {
        if (attempt.status() == StrikeStatus.AVAILABLE && attempt.action().waves().size() == 2) {
            successfulPairs.addLast(new Prefix(attempt.action(),
                    groups.indexOf(attempt.action().waves().get(1)) + 1, 0));
        }
    }

    private Optional<SeriesAction> pair() {
        if (first.isEmpty() || secondOffset >= groups.size()) {
            return Optional.empty();
        }
        int shift = first.size() > 1 ? 1 : 0;
        var second = groups.get((startIndex + secondOffset + shift) % groups.size());
        var result = new SeriesAction(target, List.of(first.get(startIndex), second));
        startIndex++;
        if (startIndex == first.size()) {
            startIndex = 0;
            secondOffset++;
        }
        return Optional.of(result);
    }

    private Optional<SeriesAction> triple() {
        if (successfulPairs.isEmpty()) {
            return Optional.empty();
        }
        var prefix = successfulPairs.removeFirst();
        var third = groups.get((prefix.start() + prefix.offset()) % groups.size());
        var waves = new ArrayList<>(prefix.action().waves());
        waves.add(third);
        // У каждого успешного префикса свой курсор: новый префикс не пропускает
        // продолжения лишь потому, что уже проверялись другие расписания.
        if (prefix.offset() + 1 < groups.size()) {
            successfulPairs.addLast(new Prefix(prefix.action(), prefix.start(), prefix.offset() + 1));
        }
        return Optional.of(new SeriesAction(target, waves));
    }

    private record Prefix(SeriesAction action, int start, int offset) {
    }
}
