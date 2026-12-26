package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.composition.ActionStatus;
import com.kniazkov.war.ai.composition.ResponseAction;
import com.kniazkov.war.ai.defense.ThreatCandidate;
import com.kniazkov.war.ai.defense.TurnMoment;
import com.kniazkov.war.ai.move.MoveAction;
import com.kniazkov.war.ai.offense.OffensiveGroup;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Один физический небоевой ответ с объединяемыми причинами, повторяемый на ветви #126.
 * @param group исходный состав и место
 * @param target каноническое место назначения
 * @param reasons предложенные причины
 * @param threats известные составы проверяемых угроз исходному и конечному местам
 */
public record PeacefulAction(OffensiveGroup group, Cell target, Set<PeacefulReason> reasons,
                             List<ThreatCandidate> threats) implements ResponseAction {
    /** Фиксирует исходные условия; не хранит заранее вычисленный маршрут. */
    public PeacefulAction {
        reasons = Set.copyOf(reasons);
        threats = threats.stream().distinct().sorted(ThreatCandidate.ORDER).toList();
    }

    /**
     * Целевое посещение особого места. Физическое действие остаётся обычным перемещением:
     * те же путь, эффекты входа, привычка и ключ, даже если цель предложена другим навыком.
     * @param group исходный состав
     * @param target место назначения
     * @param type вид особого объекта
     * @return проверяемое предложение посещения
     */
    public static PeacefulAction visit(OffensiveGroup group, Cell target, MapObject.Type type) {
        var reason = switch (type) {
            case TEMPLE -> PeacefulReason.TEMPLE;
            case LIBRARY -> PeacefulReason.LIBRARY;
            default -> throw new IllegalArgumentException("Нужно проходимое особое место");
        };
        return new PeacefulAction(group, target, Set.of(reason), List.of());
    }

    @Override
    public ActionEvaluation evaluate(ActionContext context) {
        return detailed(context).action();
    }

    /**
     * Перепроверяет состав, фактический путь, сроки, причины и привычку на общей ветви.
     * @param context актуальная расстановка и занятые носители
     * @return детальный итог независимо от предыдущего вычисления
     */
    public PeacefulEvaluation detailed(ActionContext context) {
        var position = context.position();
        if (!current(position)) {
            return rejected(PeacefulEvaluation.Status.STALE, ActionStatus.IMPOSSIBLE);
        }
        if (!permitted(position)) {
            return rejected(PeacefulEvaluation.Status.IMPOSSIBLE, ActionStatus.IMPOSSIBLE);
        }
        var action = new MoveAction(target, group.members());
        var result = action.replay(context);
        if (result.move().isEmpty()) {
            var status = result.status() == ActionStatus.UNKNOWN ? PeacefulEvaluation.Status.UNKNOWN
                    : PeacefulEvaluation.Status.IMPOSSIBLE;
            return rejected(status, result.status());
        }
        var move = result.move().orElseThrow();
        var arrival = new TurnMoment(position.round(), position.actor());
        var metadata = new PeacefulMetadata(this, position, move, arrival);
        var available = (ActionEvaluation.Available) MoveAction.outcome(position, result);
        var annotated = metadata.annotate(available);
        return new PeacefulEvaluation(PeacefulEvaluation.Status.AVAILABLE, annotated, metadata.reasons(),
                metadata.threats(), Optional.of(arrival), Optional.of(move));
    }

    private boolean current(PresumedPosition position) {
        return group.members().stream().allMatch(ref -> position.roster().fighter(ref)
                .filter(fighter -> fighter.cell().equals(group.origin()) && fighter.model().owner() == position.actor())
                .isPresent());
    }

    private boolean permitted(PresumedPosition position) {
        return position.map().contains(target) && position.site(target).equals(target)
                && position.map().objectAt(target).filter(item -> item.type() != MapObject.Type.CASTLE
                && item.type() != MapObject.Type.TEMPLE && item.type() != MapObject.Type.LIBRARY).isEmpty();
    }

    private static PeacefulEvaluation rejected(PeacefulEvaluation.Status status, ActionStatus action) {
        return new PeacefulEvaluation(status, new ActionEvaluation.Rejected(action), Set.of(), List.of(),
                Optional.empty(), Optional.empty());
    }
}
