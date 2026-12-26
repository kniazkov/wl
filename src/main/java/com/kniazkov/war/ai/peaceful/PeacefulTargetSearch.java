package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.defense.ThreatCandidate;
import com.kniazkov.war.ai.offense.OffensiveGroup;
import com.kniazkov.war.core.map.Cell;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Чередование стека отправления и составов для одной цели. */
final class PeacefulTargetSearch {
    private final Cell target;
    private final boolean mandatory;
    private final List<Source> sources;
    private final List<PeacefulAttempt> attempts = new ArrayList<>();
    private final BigInteger total;
    private final int layers;
    private int index;
    private int layer;

    PeacefulTargetSearch(Cell target, PeacefulCatalog catalog, ActionContext context) {
        this.target = target;
        mandatory = catalog.mandatoryTargets().contains(target);
        sources = catalog.stacks().stream().flatMap(stack -> stack.targets().stream()
                .filter(item -> item.cell().equals(target)).map(item -> source(context, stack, item)))
                .sorted(Comparator.comparingInt((Source source) -> distance(source.origin(), target))
                        .thenComparing(Source::origin, Cell.ROW_ORDER)).toList();
        total = sources.stream().map(Source::total).reduce(BigInteger.ZERO, BigInteger::add);
        layers = sources.stream().mapToInt(source -> source.groups().size()).max().orElse(0);
    }

    private static Source source(ActionContext context, PeacefulStack stack, PeacefulTarget target) {
        var groups = stack.groupsFor(context.position(), target);
        var total = BigInteger.valueOf(stack.omittedGroups()).add(BigInteger.valueOf(groups.size()));
        var ordered = largestFirst(groups);
        return new Source(stack.origin(), target, ordered, total);
    }

    private static List<OffensiveGroup> largestFirst(List<OffensiveGroup> groups) {
        if (groups.isEmpty()) {
            return groups;
        }
        int best = 0;
        for (int i = 1; i < groups.size(); i++) {
            if (groups.get(i).members().size() > groups.get(best).members().size()) {
                best = i;
            }
        }
        var ordered = new ArrayList<>(groups);
        ordered.addFirst(ordered.remove(best));
        return List.copyOf(ordered);
    }

    boolean mandatory() {
        return mandatory;
    }

    Cell target() {
        return target;
    }

    int priority() {
        return sources.stream().flatMap(source -> source.target().reasons().stream())
                .mapToInt(PeacefulReason::ordinal).min().orElse(Integer.MAX_VALUE);
    }

    int distance() {
        return sources.isEmpty() ? Integer.MAX_VALUE : distance(sources.getFirst().origin(), target);
    }

    boolean advance(ActionContext context, List<ThreatCandidate> threats) {
        while (!sources.isEmpty() && layer < layers) {
            var source = sources.get(index);
            int offset = layer;
            index++;
            if (index == sources.size()) {
                index = 0;
                layer++;
            }
            if (offset < source.groups().size()) {
                var action = new PeacefulAction(source.groups().get(offset), target, source.target().reasons(),
                        threats.stream().filter(item -> item.target().equals(target)
                                || item.target().equals(source.origin())).toList());
                attempts.add(new PeacefulAttempt(action, action.detailed(context)));
                return true;
            }
        }
        return false;
    }

    PeacefulTargetReport report() {
        return new PeacefulTargetReport(target, mandatory, attempts,
                total.subtract(BigInteger.valueOf(attempts.size())));
    }

    private static int distance(Cell first, Cell second) {
        return Math.max(Math.abs(first.x() - second.x()), Math.abs(first.y() - second.y()));
    }

    private record Source(Cell origin, PeacefulTarget target, List<OffensiveGroup> groups, BigInteger total) {
    }
}
