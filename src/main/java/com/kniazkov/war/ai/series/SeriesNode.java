package com.kniazkov.war.ai.series;

import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strike.SingleStrike;
import com.kniazkov.war.ai.strike.StrikeBranch;
import java.util.List;

/** Дерево условного продолжения одного решения, не прогноз следующей стороны. */
public sealed interface SeriesNode {
    /**
     * Проверенный удар и следующие решения только по условным последствиям этого удара.
     * @param strike один расчёт P10
     * @param edges ветви в порядке распределения P10
     */
    record Attack(SingleStrike strike, List<Edge> edges) implements SeriesNode {
        /** Сохраняет все непосредственные ветви. */
        public Attack {
            edges = List.copyOf(edges);
        }
    }

    /**
     * Остановка в одной возможной позиции.
     * @param position состояние после всех фактически исполненных в ветви приказов
     * @param reason причина прекращения
     */
    record Stop(PresumedPosition position, StopReason reason) implements SeriesNode {
    }

    /**
     * Условие перехода и далее исполнимая часть расписания.
     * @param outcome непосредственный результат с условной вероятностью
     * @param next продолжение на его расстановке
     */
    record Edge(StrikeBranch outcome, SeriesNode next) {
    }

    /** Почему в этой ветви больше не атакуем цель. */
    enum StopReason {
        /** Защитники разбиты; дальнейшие удары отменены, даже если поле осталось пустым. */
        CAPTURED,
        /** Запланированные попытки закончились. */
        FINISHED,
        /** Следующий отряд не может оплатить или выполнить законную атаку. */
        UNAVAILABLE
    }
}
