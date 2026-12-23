package com.kniazkov.war.rules.bonus;

import com.kniazkov.war.core.bonus.Bonus;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Результат переноса отмеченных экземпляров между двумя списками вещей.
 *
 * @param remaining что осталось у отправителя в прежнем порядке
 * @param combined вещи получателя с добавленными в конец экземплярами
 */
public record BonusTransfer(List<Bonus> remaining, List<Bonus> combined) {
    /** Фиксирует оба списка независимо от дальнейших изменений исходных коллекций. */
    public BonusTransfer {
        remaining = List.copyOf(remaining);
        combined = List.copyOf(combined);
    }

    /**
     * Разбирает список отправителя один раз. Порядок обхода множества отметок на результат не влияет.
     *
     * @param source вещи отправителя до переноса
     * @param target вещи получателя до переноса
     * @param indices номера отмеченных строк исходного списка, начиная с нуля
     * @return содержимое обоих списков после операции
     * @throws IllegalArgumentException если ничего не выбрано или хотя бы одной строки нет
     */
    public static BonusTransfer move(List<Bonus> source, List<Bonus> target, Set<Integer> indices) {
        var selected = Set.copyOf(indices);
        if (selected.isEmpty() || selected.stream().anyMatch(index -> index < 0 || index >= source.size())) {
            throw new IllegalArgumentException("Нужно выбрать существующие экземпляры бонусов");
        }
        var remaining = new ArrayList<Bonus>(source.size() - selected.size());
        var combined = new ArrayList<>(target);
        int index = 0;
        for (Bonus bonus : source) {
            var destination = selected.contains(index) ? combined : remaining;
            destination.add(bonus);
            index++;
        }
        return new BonusTransfer(remaining, combined);
    }
}
