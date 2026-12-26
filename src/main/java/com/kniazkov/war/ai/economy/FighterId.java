package com.kniazkov.war.ai.economy;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;

/** Ссылка календаря на известного бойца или конкретное будущее пополнение. */
public sealed interface FighterId {
    /**
     * Участник исходного снимка.
     * @param reference постоянный свой номер либо чужой видимый значок
     */
    record Known(FighterRef reference) implements FighterId {
    }

    /**
     * Один выпуск замка, не выдуманный номер в партии.
     * @param round раунд появления
     * @param castle источник заказа
     */
    record Release(int round, Cell castle) implements FighterId {
    }

    /**
     * Прибытие во время явно заданного события.
     * @param event ключ события найма или награды
     * @param index номер бойца в этом событии
     */
    record Arrival(String event, int index) implements FighterId {
    }
}
