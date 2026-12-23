package com.kniazkov.war.core.side;

/**
 * Принадлежность воина, стека или замка. Вести свой ход и отдавать приказы может только {@link Side}.
 */
public sealed interface Owner permits Side, Neutral {
    /** Нейтральный замок или его защитник. */
    Owner NEUTRAL = Neutral.INSTANCE;
}
