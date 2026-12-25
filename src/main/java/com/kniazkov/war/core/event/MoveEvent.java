package com.kniazkov.war.core.event;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import java.util.BitSet;
import java.util.List;

/** Видимые всем события одной команды. Содержат только пройденный путь и исход столкновения. */
public sealed interface MoveEvent {
    /** {@return цвет действующей стороны} */
    Side side();

    /**
     * Завершённый участок пути до остановки.
     * @param side сторона
     * @param origin исходная клетка
     * @param units открытые типы двигавшихся воинов по порядку строя
     * @param steps фактические шаги по порядку, без исходной клетки
     */
    record Walk(Side side, Cell origin, List<UnitType> units, List<Cell> steps) implements MoveEvent {
        /** Фиксирует непустой путь. */
        public Walk {
            units = List.copyOf(units);
            steps = List.copyOf(steps);
            if (steps.isEmpty() || units.isEmpty()) {
                throw new IllegalArgumentException("Для показа нужны воины и пройденный путь");
            }
        }
    }

    /**
     * Выбывшие за один поединок. Места отсчитываются с нуля в начальном строю стороны.
     * @param attacker проиграл атакующий
     * @param slot место проигравшего, в том числе спасённого рыцаря
     * @param fallen места воинов, одновременно лишившихся опоры
     */
    record Defeat(boolean attacker, int slot, List<Integer> fallen) {
        /** Фиксирует одновременные потери. */
        public Defeat {
            fallen = List.copyOf(fallen);
        }
    }

    /**
     * Завершённый бой без сведений о вещах, награде, бросках и закрытых характеристиках воинов.
     * @param side атакующая сторона
     * @param target место боя
     * @param defender сторона защиты
     * @param attackers строй нападающих
     * @param defenders строй защитников от переднего ряда к заднему
     * @param duels последовательность поединков
     */
    record Fight(Side side, Cell target, Owner defender, List<UnitType> attackers,
                 List<UnitType> defenders, List<Defeat> duels) implements MoveEvent {
        /** Проверяет, что каждый выбывший присутствовал в строю до своего поединка. */
        public Fight {
            attackers = List.copyOf(attackers);
            defenders = List.copyOf(defenders);
            duels = List.copyOf(duels);
            var top = new BitSet();
            var bottom = new BitSet();
            top.set(0, defenders.size());
            bottom.set(0, attackers.size());
            for (var duel : duels) {
                if (top.isEmpty() || bottom.isEmpty()) {
                    throw new IllegalArgumentException("Поединок без соперника");
                }
                var line = duel.attacker() ? bottom : top;
                remove(line, duel.slot());
                duel.fallen().forEach(slot -> remove(line, slot));
            }
            if (duels.isEmpty() || top.isEmpty() == bottom.isEmpty()) {
                throw new IllegalArgumentException("Нет исхода боя");
            }
        }

        private static void remove(BitSet line, int slot) {
            if (slot < 0 || !line.get(slot)) {
                throw new IllegalArgumentException("Пустое место в строю");
            }
            line.clear(slot);
        }
    }
}
