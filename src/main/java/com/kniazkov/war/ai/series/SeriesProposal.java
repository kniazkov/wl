package com.kniazkov.war.ai.series;

import com.kniazkov.war.ai.response.ResponseEvaluation;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import com.kniazkov.war.ai.response.ResponseStep;
import com.kniazkov.war.ai.strength.FighterRef;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** Канонический план серии: реально возможные действия и условия, а не непроверенные будущие попытки. */
final class SeriesProposal {
    private SeriesProposal() {
    }

    static ResponseProposal of(SeriesNode.Attack root, List<SeriesOutcome> outcomes) {
        var first = root.strike().proposal();
        var step = first.plan().steps().getFirst();
        var members = new HashSet<FighterRef>();
        collect(root, members, java.util.Collections.newSetFromMap(new IdentityHashMap<>()));
        var detail = "series:" + new SeriesSignature().signature(root);
        var series = new ResponseStep(step.kind(), step.origin(), step.target(), members, detail);
        return new ResponseProposal(step.kind() + ":" + detail, new ResponsePlan(List.of(series)),
                new ResponseEvaluation.Outcomes(outcomes.stream().map(SeriesOutcome::value).toList()),
                first.requiredTargets(), first.habits());
    }

    private static void collect(SeriesNode node, Set<FighterRef> members, Set<SeriesNode> visited) {
        if (visited.add(node) && node instanceof SeriesNode.Attack attack) {
            members.addAll(attack.strike().proposal().plan().steps().getFirst().members());
            attack.edges().forEach(edge -> collect(edge.next(), members, visited));
        }
    }
}
