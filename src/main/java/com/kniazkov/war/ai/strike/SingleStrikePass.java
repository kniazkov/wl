package com.kniazkov.war.ai.strike;

import com.kniazkov.war.ai.approach.ApproachPass;
import com.kniazkov.war.ai.approach.ApproachQuery;
import com.kniazkov.war.ai.approach.PresumedApproach;
import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.response.ResponseOutcome;
import com.kniazkov.war.rules.combat.BattleDistribution;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleScenario;
import java.util.Optional;
import java.util.stream.Collectors;

/** P14: один удар в текущем ходу, через законный подход P03–P07 и точное распределение P10. */
public enum SingleStrikePass implements Pass<ApproachQuery, Optional<SingleStrike>> {
    /** Не запускает чужой ход, серию ударов или рекурсивный прогноз. */
    INSTANCE;

    @Override
    public Optional<SingleStrike> analyze(ApproachQuery query) {
        return ApproachPass.INSTANCE.analyze(query).map(approach -> evaluate(query.position(), approach));
    }

    private static SingleStrike evaluate(PresumedPosition before, PresumedApproach approach) {
        var scenario = approach.battle();
        // P09: до удара в пределах того же цвета и хода другие стороны не перемещают резерв.
        // Поэтому берём находящийся у цели гарнизон, уже изменённый предыдущими условными действиями.
        var branches = BattleEstimate.distribute(scenario).branches().stream()
                .map(branch -> advance(before, approach.position(), scenario, branch)).toList();
        return new SingleStrike(approach, branches, StrikeProposal.of(approach, branches));
    }

    private static StrikeBranch advance(PresumedPosition before, PresumedPosition atTarget, BattleScenario scenario,
                                        BattleDistribution.Branch branch) {
        var after = atTarget.afterBattle(scenario, branch.outcome());
        var lost = before.roster().identities().values().stream()
                .filter(ref -> before.roster().fighter(ref).isPresent() && after.roster().fighter(ref).isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        var value = new ResponseOutcome(branch.probability(), MaterialChanges.between(before, after), end(after));
        return new StrikeBranch(after, branch.outcome(), lost, value);
    }

    private static ResponseOutcome.End end(PresumedPosition position) {
        if (!position.active().contains(position.actor())) {
            return ResponseOutcome.End.LOSES;
        }
        return position.active().size() == 1 ? ResponseOutcome.End.WINS : ResponseOutcome.End.CONTINUES;
    }
}
