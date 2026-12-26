package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.defense.ThreatCandidate;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.TreeMap;

/** Дедупликация лишь действительно тождественных физических переходов и условных исходов. */
final class PeacefulCanonical {
    private static final Comparator<PeacefulAction> ORDER = Comparator
            .comparing((PeacefulAction item) -> item.group().origin(), Cell.ROW_ORDER)
            .thenComparing(PeacefulAction::target, Cell.ROW_ORDER)
            .thenComparing((a, b) -> compareMembers(a, b))
            .thenComparing(item -> item.reasons().stream().sorted().toList().toString())
            .thenComparing((a, b) -> Arrays.compare(a.threats().toArray(ThreatCandidate[]::new),
                    b.threats().toArray(ThreatCandidate[]::new), ThreatCandidate.ORDER));
    private final TreeMap<ResponsePlan, Entry> entries = new TreeMap<>(ResponsePlan.ORDER);

    void add(PeacefulAttempt attempt) {
        if (attempt.evaluation().action() instanceof ActionEvaluation.Available available) {
            var entry = new Entry(PeacefulAnswer.of(attempt), available);
            entries.merge(available.proposal().plan(), entry, PeacefulCanonical::merge);
        }
    }

    List<PeacefulAnswer> answers() {
        return entries.values().stream().map(Entry::answer).toList();
    }

    private static Entry merge(Entry first, Entry second) {
        var old = first.answer();
        var next = second.answer();
        if (!old.proposal().evaluation().equals(next.proposal().evaluation())
                || !first.available().branches().equals(second.available().branches())) {
            throw new IllegalStateException("Тождественный физический план имеет разные условные исходы");
        }
        var reasons = new HashSet<>(old.reasons());
        reasons.addAll(next.reasons());
        var required = new HashSet<>(old.proposal().requiredTargets());
        required.addAll(next.proposal().requiredTargets());
        var habits = new HashSet<>(old.proposal().habits());
        habits.addAll(next.proposal().habits());
        var equivalents = new ArrayList<>(old.equivalents());
        equivalents.addAll(next.equivalents());
        var ordered = equivalents.stream().distinct().sorted(ORDER).toList();
        var representative = representative(ordered);
        var proposal = new ResponseProposal(old.proposal().key(), old.proposal().plan(), old.proposal().evaluation(),
                required, habits);
        var answer = new PeacefulAnswer(representative, proposal, reasons, ordered);
        return new Entry(answer, first.available());
    }

    private static PeacefulAction representative(List<PeacefulAction> ordered) {
        var first = ordered.getFirst();
        var reasons = new HashSet<PeacefulReason>();
        ordered.forEach(item -> reasons.addAll(item.reasons()));
        var threats = ordered.stream().flatMap(item -> item.threats().stream()).toList();
        // Перепроверяется один устойчивый выбор участников. Другие исходные описания
        // сохранены, но не подставляются вместо него молча на изменённой ветви.
        return new PeacefulAction(first.group(), first.target(), reasons, threats);
    }

    private static int compareMembers(PeacefulAction a, PeacefulAction b) {
        return Arrays.compare(a.group().members().stream().sorted(FighterRef.ORDER).toArray(FighterRef[]::new),
                b.group().members().stream().sorted(FighterRef.ORDER).toArray(FighterRef[]::new), FighterRef.ORDER);
    }

    private record Entry(PeacefulAnswer answer, ActionEvaluation.Available available) {
    }
}
