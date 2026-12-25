package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.generation.balance.BalanceResult.Timing;
import com.kniazkov.war.generation.content.ContentResult.Castle;
import com.kniazkov.war.rules.combat.AssaultOdds;
import java.math.BigDecimal;
import java.util.List;

/** Сроки одиночного и совместного штурма одной цели из любой клетки у стен. */
final class Assaults {
    static final BigDecimal HALF = new BigDecimal("0.5");
    private static final int KNIGHT = UnitCatalog.V1.knight().strength();
    private final AssaultOdds odds;
    private final Boolean[][] enough = new Boolean[10][10];
    private int first = Board.NEVER;
    private int likely = Board.NEVER;

    Assaults(Castle target) {
        odds = new AssaultOdds(target.garrison().stream().map(UnitType::strength).toList(), target.fortification());
    }

    // Отряды могут встретиться у стен, но не атаковать вместе из разных клеток.
    void consider(int[] knight, int[] companion, int strength) {
        for (int i = 0; i < knight.length; i++) {
            if (knight[i] != Board.NEVER) {
                check(knight[i], 0, Math.min(9, KNIGHT + i));
            }
            if (companion[i] != Board.NEVER) {
                int force = Math.min(9, strength + i);
                check(companion[i], force, 0);
                for (int j = 0; j < knight.length; j++) {
                    check(Math.max(companion[i], knight[j]), force, Math.min(9, KNIGHT + j));
                }
            }
        }
    }

    // Рыцарь летит вместе с носителем и посещает те же храмы. У обоих должны оставаться два очка.
    void flying(int[] mounted, int[] flyer, int strength) {
        for (int i = 0; i < flyer.length; i++) {
            int force = Math.min(9, strength + i);
            check(flyer[i], force, 0);
            check(mounted[i], force, Math.min(9, KNIGHT + i));
        }
    }

    private void check(int round, int companion, int knight) {
        first = Math.min(first, round);
        if (round >= likely) {
            return;
        }
        if (enough[companion][knight] == null) {
            var powers = companion == 0 || knight == 0 ? List.of(companion + knight) : List.of(companion, knight);
            enough[companion][knight] = odds.capture(List.of(powers)).compareTo(HALF) >= 0;
        }
        if (enough[companion][knight]) {
            likely = round;
        }
    }

    Timing timing() {
        return Timing.of(first, likely);
    }
}
