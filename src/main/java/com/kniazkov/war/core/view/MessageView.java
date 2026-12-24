package com.kniazkov.war.core.view;

import com.kniazkov.war.core.economy.PayrollLoss;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.ruins.RuinsReward;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.ProductionNotice;
import java.util.List;
import java.util.Objects;

/** Сообщение, для продолжения которого нужен ответ человека. */
public sealed interface MessageView extends PendingDecision {
    /**
     * Первое сообщение о выпуске.
     * @param notice предупреждение или срыв выпуска
     */
    record Production(ProductionNotice notice) implements MessageView {
        /** Проверяет наличие сообщения. */
        public Production {
            Objects.requireNonNull(notice, "notice");
        }
    }

    /**
     * Собственные потери при расчёте жалования.
     * @param losses выбывшие воины
     */
    record Desertion(List<PayrollLoss> losses) implements MessageView {
        /** Сохраняет сводку. */
        public Desertion {
            losses = List.copyOf(losses);
        }
    }

    /**
     * Уже выданная награда.
     * @param site клетка взятых руин
     * @param reward исходная награда
     * @param joined фактическое число присоединившихся воинов
     */
    record Reward(Cell site, RuinsReward reward, int joined) implements MessageView {
        /** Проверяет число воинов относительно предложенной группы. */
        public Reward {
            Objects.requireNonNull(site, "site");
            Objects.requireNonNull(reward, "reward");
            int count = reward instanceof UnitsReward units ? units.count() : 0;
            if (joined < 0 || joined > count) {
                throw new IllegalArgumentException("Неверное число присоединившихся воинов");
            }
        }
    }

    /** Предложение остаться наблюдателем. */
    enum Observation implements MessageView {
        /** Игрок потерял последний замок. */
        INSTANCE
    }

    /**
     * Итог партии.
     * @param winner победившая сторона
     */
    record Victory(Side winner) implements MessageView {
        /** Проверяет наличие победителя. */
        public Victory {
            Objects.requireNonNull(winner, "winner");
        }
    }
}
