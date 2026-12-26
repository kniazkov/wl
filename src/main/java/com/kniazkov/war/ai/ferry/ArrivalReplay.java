package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.rules.stack.StackOrder;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Проверка совместимости нескольких маршрутов прибытия в общей временной линии. */
public final class ArrivalReplay {
    private ArrivalReplay() {
    }

    /**
     * Проверяет все выбранные маршруты до указанного хода на общей проекции.
     * @param view исходные сведения владельца
     * @param moment начало отсчёта
     * @param plans выбранные независимо рассчитанные пути
     * @param round последний доступный ход обороняющейся стороны, -1 до первого хода
     * @param castles замки, составы которых нужно вернуть
     * @return фактические составы проекции или отсутствие совместимого исполнения
     */
    public static Optional<Map<Cell, List<UnitId>>> at(Inspection view, AssaultQuery.Moment moment,
                                                       List<ArrivalPlan> plans, int round, Set<Cell> castles) {
        if (!independent(plans)) {
            return Optional.empty();
        }
        var board = new FleetBoard(view);
        if (moment == AssaultQuery.Moment.FULL_TURN) {
            board.refresh();
        }
        var voyage = new AssaultVoyage(board, Set.of());
        // Стабильная сортировка сохраняет порядок действий одного пути в пределах раунда.
        var steps = plans.stream().flatMap(plan -> plan.steps().stream()).filter(step -> step.round() <= round)
                .sorted(Comparator.comparingInt(AssaultStep::round)).toList();
        if (!voyage.merge(steps)) {
            return Optional.empty();
        }
        return Optional.of(castles.stream().collect(Collectors.toUnmodifiableMap(cell -> cell,
                cell -> voyage.board.units(cell).stream().sorted(StackOrder.INSTANCE).map(Unit::id).toList())));
    }

    private static boolean independent(List<ArrivalPlan> plans) {
        var used = new HashSet<UnitId>();
        for (var plan : plans) {
            var resources = new HashSet<>(plan.carriers());
            plan.steps().forEach(step -> resources.addAll(step.members()));
            if (resources.stream().anyMatch(used::contains)) {
                return false;
            }
            used.addAll(resources);
        }
        return true;
    }
}
