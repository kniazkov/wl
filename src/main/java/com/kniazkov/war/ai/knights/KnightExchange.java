package com.kniazkov.war.ai.knights;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OwnStackView;
import com.kniazkov.war.core.view.PickupView;
import com.kniazkov.war.core.view.RuinsInspectionView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Обмены одной стороны на текущем ходу. Каждый перенос выполняет ядро обычной командой. */
public final class KnightExchange {
    private final Map<Cell, Plan> plans = new HashMap<>();

    /** Начинает ход без ранее рассчитанных обменов. */
    public KnightExchange() {
    }

    /**
     * Завершает обязательный подбор на месте встречи до возобновления движения.
     * @param view доступные сведения стороны
     * @param pickup текущее предложение подбора
     * @return перенос предметов или закрытие разобранного мешка
     */
    public BonusCommand answer(Inspection view, PickupView pickup) {
        if (pickup.knights().size() == 1) {
            return BonusCommand.Answer.TAKE_ALL;
        }
        var stack = view.ownStack(pickup.cell()).orElseThrow();
        return transfer(view, stack, pickup.bonuses()).orElse(BonusCommand.Answer.CLOSE);
    }

    /**
     * Проверяет встречи в начале хода и после каждого приказа, в том числе при нуле очков движения.
     * @param view текущий осмотр
     * @return следующий перенос либо пустой результат, если можно перейти к другим приказам
     */
    public Optional<Command> next(Inspection view) {
        for (var cell : view.ownStackCells()) {
            var stack = view.ownStack(cell).orElseThrow();
            if (stack.units().stream().noneMatch(unit -> unit.type().canCarryBonuses())
                    || !view.map().hasGround(cell)
                    || view.ruins(cell).filter(info -> info != RuinsInspectionView.TAKEN).isPresent()) {
                continue;
            }
            var bag = view.bag(cell);
            if (bag != BagInspectionView.HIDDEN) {
                var items = bag instanceof BagInspectionView.Opened open ? open.bag().bonuses() : List.<Bonus>of();
                var move = transfer(view, stack, items);
                if (move.isPresent()) {
                    return Optional.of(move.orElseThrow());
                }
            }
        }
        return Optional.empty();
    }

    private Optional<BonusCommand> transfer(Inspection view, OwnStackView stack, List<Bonus> items) {
        var meeting = Meeting.at(stack, items);
        if (items.isEmpty() && (meeting.knights().size() == 1
                || meeting.knights().stream().allMatch(knight -> knight.bonuses().isEmpty()))) {
            return Optional.empty();
        }
        var plan = plans.get(stack.cell());
        if (plan == null || !plan.expected().equals(meeting)) {
            var division = new Division(meeting, knight -> KnightTask.of(view, stack, knight));
            plan = new Plan(meeting, division.split());
        }
        var move = meeting.next(plan.shares());
        if (move.isEmpty()) {
            plans.put(stack.cell(), plan);
            return Optional.empty();
        }
        var command = move.orElseThrow();
        plans.put(stack.cell(), new Plan(meeting.after(command), plan.shares()));
        return Optional.of(command);
    }

    private record Plan(Meeting expected, Map<UnitId, List<Bonus>> shares) { }
}
