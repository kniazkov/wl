package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.event.MoveEvent.Fight;
import java.util.BitSet;

/** Начальная пауза, затем два кадра поединка. Места в обоих рядах закреплены до закрытия окна. */
final class DuelSequence {
    private static final int DUEL = 2000;
    private static final int FIGHTERS = 1400;
    private final Fight battle;
    private final int resultDelay;
    private final int speedIndex;
    private final BitSet top = new BitSet();
    private final BitSet bottom = new BitSet();
    private int index;
    private boolean opening = true;
    private boolean swords;

    DuelSequence(Fight battle, boolean humanAttack, int speed) {
        this.battle = battle;
        resultDelay = humanAttack ? 5000 : 500;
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
        if (opening) {
            return DUEL >> speedIndex;
        }
        // Округляем абсолютные границы, а не длительности кадров независимо:
        // восемь поединков даже при 8× занимают ровно 1000 мс, без дрейфа.
        int start = index * DUEL;
        int split = (start + FIGHTERS) >> speedIndex;
        return swords ? ((start + DUEL) >> speedIndex) - split : split - (start >> speedIndex);
    }

    void advance() {
        if (opening) {
            opening = false;
        } else if (!swords) {
            swords = true;
        } else {
            remove();
        }
    }

    void result() {
        opening = false;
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
