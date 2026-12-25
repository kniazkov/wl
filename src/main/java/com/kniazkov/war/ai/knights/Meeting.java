package com.kniazkov.war.ai.knights;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand.Direction;
import com.kniazkov.war.core.command.BonusCommand.Transfer;
import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.OwnStackView;
import com.kniazkov.war.rules.bonus.BonusTransfer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Участники одной встречи в порядке номеров. После передачи их места в строю меняются. */
record Meeting(List<Unit> knights, List<MoveOrder> orders, List<Bonus> bag) {
    Meeting {
        knights = List.copyOf(knights);
        orders = List.copyOf(orders);
        bag = List.copyOf(bag);
    }

    static Meeting at(OwnStackView stack, List<Bonus> bag) {
        var knights = stack.units().stream().filter(unit -> unit.type().canCarryBonuses())
                .sorted(Comparator.comparing(Unit::id)).toList();
        return new Meeting(knights, stack.orders(), bag);
    }

    Optional<Transfer> next(Map<UnitId, List<Bonus>> shares) {
        for (var knight : knights) {
            var excess = indices(knight.bonuses(), shares.get(knight.id()), knight.bonuses());
            if (!excess.isEmpty()) {
                return Optional.of(new Transfer(knight.id(), Direction.DROP, excess));
            }
        }
        for (var knight : knights) {
            var missing = indices(shares.get(knight.id()), knight.bonuses(), bag);
            if (!missing.isEmpty()) {
                return Optional.of(new Transfer(knight.id(), Direction.PICK_UP, missing));
            }
        }
        return Optional.empty();
    }

    /** Находим в источнике первые экземпляры разности двух наборов с учётом повторов. */
    private Set<Integer> indices(List<Bonus> requested, List<Bonus> excluded, List<Bonus> source) {
        int[] counts = new int[Bonus.values().length];
        requested.forEach(item -> counts[item.ordinal()]++);
        excluded.forEach(item -> counts[item.ordinal()]--);
        var result = new HashSet<Integer>();
        for (int i = 0; i < source.size(); i++) {
            if (counts[source.get(i).ordinal()]-- > 0) {
                result.add(i);
            }
        }
        return result;
    }

    /** Ожидаемые списки после одной команды. Сверяем их с новым осмотром до следующей передачи. */
    Meeting after(Transfer command) {
        var updated = new ArrayList<>(knights);
        int index = 0;
        while (!updated.get(index).id().equals(command.knight())) {
            index++;
        }
        var knight = updated.get(index);
        boolean drop = command.direction() == Direction.DROP;
        var move = BonusTransfer.move(drop ? knight.bonuses() : bag, drop ? bag : knight.bonuses(), command.indices());
        updated.set(index, knight.withBonuses(drop ? move.remaining() : move.combined()));
        return new Meeting(updated, orders, drop ? move.combined() : move.remaining());
    }
}
