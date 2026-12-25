package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.event.MoveEvent.Fight;
import com.kniazkov.war.core.side.Side;
import java.util.BitSet;

/** Два кадра поединка. Места в обоих рядах закреплены до закрытия окна. */
final class DuelSequence {
    private final Fight battle;
    private final int resultDelay;
    private final int speedIndex;
    private final BitSet top = new BitSet();
    private final BitSet bottom = new BitSet();
    private int index;
    private boolean swords;

    DuelSequence(Fight battle, Side human, int speed) {
        this.battle = battle;
        resultDelay = battle.side() == human ? 5000 : 500;
        speedIndex = speed;
    }

    Fight battle() {
        return battle;
    }

    boolean finished() {
        return index == battle.duels().size();
    }

    boolean vacant(boolean attacker, int slot) {
        return (attacker ? bottom : top).get(slot);
    }

    boolean crossed(boolean attacker, int slot) {
        if (!swords) {
            return false;
        }
        var loser = battle.duels().get(index);
        return loser.attacker() == attacker && loser.slot() == slot;
    }

    int delay() {
        if (finished()) {
            return resultDelay;
        }
        // Округляем границы, чтобы восемь поединков даже при 8× заняли ровно 500 мс.
        int start = index * 1000;
        int split = (start + 700) >> speedIndex;
        return swords ? ((start + 1000) >> speedIndex) - split : split - (start >> speedIndex);
    }

    void advance() {
        if (!swords) {
            swords = true;
        } else {
            remove();
        }
    }

    void result() {
        while (!finished()) {
            remove();
        }
    }

    private void remove() {
        var defeat = battle.duels().get(index++);
        var lost = defeat.attacker() ? bottom : top;
        lost.set(defeat.slot());
        defeat.fallen().forEach(lost::set);
        swords = false;
    }
}
