package com.kniazkov.war.ai.economy;

import com.kniazkov.war.ai.battle.ObservedOutcome;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.recruitment.KnightOffer;
import com.kniazkov.war.core.ruins.RuinsReward;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Optional;
import java.util.Set;

/** Явно заданные события конкретной ветви, а не ожидания случайной добычи. */
public sealed interface CalendarAction {
    /**
     * Бесплатный выбор или остановка заказа.
     * @param castle свой замок
     * @param type новый тип или пустой заказ
     */
    record Order(Cell castle, Optional<UnitType> type) implements CalendarAction {
    }

    /**
     * Разовая плата, которую нужно внести к заданному событию.
     * @param gold сумма
     */
    record Expense(long gold) implements CalendarAction {
    }

    /**
     * Разовое поступление в этой ветви.
     * @param gold сумма
     * @param contingent зависит ли поступление от выбранного исхода
     */
    record Receipt(long gold, boolean contingent) implements CalendarAction {
    }

    /**
     * Известное предложение рыцаря и фактическая оплата при размещении всей свиты.
     * @param castle замок найма
     * @param offer цена и состав
     */
    record Hire(Cell castle, KnightOffer offer) implements CalendarAction {
    }

    /**
     * Успешное обследование, уже выбранное в этой ветви.
     * @param ruin место награды
     * @param knight получатель
     * @param reward конкретная полученная награда
     */
    record Loot(Cell ruin, FighterId knight, RuinsReward reward) implements CalendarAction {
    }

    /**
     * Законное добровольное увольнение из одного стека.
     * @param fighters выбранный состав
     */
    record Dismiss(Set<FighterId> fighters) implements CalendarAction {
        /** Фиксирует состав. */
        public Dismiss {
            fighters = Set.copyOf(fighters);
        }
    }

    /**
     * Прибытие по проверенному маршруту P03–P07 до следующего расчёта.
     * @param fighters участники
     * @param destination место прибытия
     */
    record Move(Set<FighterId> fighters, Cell destination) implements CalendarAction {
        /** Фиксирует состав. */
        public Move {
            fighters = Set.copyOf(fighters);
        }
    }

    /**
     * Одна условная ветвь P10: уцелевшие, потери, отступление и возможный захват.
     * @param target место удара
     * @param outcome конкретный исход
     */
    record Battle(Cell target, ObservedOutcome outcome) implements CalendarAction {
    }

    /**
     * Потери в уже выбранной ветви будущего боя, в том числе ранее выпущенных бойцов.
     * @param fighters конкретные выбывшие, не усреднённое число
     */
    record Losses(Set<FighterId> fighters) implements CalendarAction {
        /** Фиксирует состав потерь. */
        public Losses {
            fighters = Set.copyOf(fighters);
        }
    }

    /**
     * Передача пустого города при успешном действии другого прохода.
     * @param castle город, в котором не осталось прежних защитников
     */
    record Capture(Cell castle) implements CalendarAction {
    }
}
