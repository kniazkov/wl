package com.kniazkov.war.core.turn;

/** Следующее действие ядра. У общего этапа нет активного цвета. */
public enum TurnPhase {
    /** Показать следующее сообщение замка человека. */
    PRODUCTION_NOTICE(true),
    /** Начислить налоги и выплатить жалование одной стороне. */
    PAYROLL(true),
    /** Показать человеку сводку потерь после расчёта всех сторон. */
    DESERTION_NOTICE(true),
    /** Восстановить очки движения по составу уцелевших стеков. */
    MOVEMENT(false),
    /** Записать оценку силы сторон для одного компьютерного игрока. */
    ASSESSMENT(true),
    /** Проверить срок, деньги и места для очередной стороны. */
    RECRUITMENT(true),
    /** Дождаться ответа на сохранённое предложение. */
    RECRUITMENT_DECISION(true),
    /** Показать человеку уже оплаченную группу. */
    RECRUITMENT_ARRIVALS(true),
    /** Предложить владельцу рыцарей вещи в первом доступном мешке до следующего приказа. */
    PICKUP(true),
    /** Показать награду за руины перед подбором вещей. */
    RUINS_REWARD(true),
    /** Управлять захваченным замком до закрытия окна его новым владельцем. */
    CASTLE_PRODUCTION(true),
    /** Принимать приказы до конца хода стороны. */
    ORDERS(true),
    /** Завершить производство всех замков в конце текущего раунда. */
    PRODUCTION(false),
    /** Человек выбыл. Цвет указывает, чей ход продолжится при выборе наблюдения. */
    OBSERVATION_DECISION(true),
    /** Осталась одна сторона. Человек видит победу или поражение. */
    VICTORY(true),
    /** Победитель определился уже во время наблюдения. */
    OBSERVATION_END(true),
    /** Результат закрыт или наблюдение завершено. Возобновление невозможно. */
    CLOSED(false);

    private final boolean bySide;

    TurnPhase(boolean bySide) {
        this.bySide = bySide;
    }

    /**
     * Указывает, требуется ли цвет для этого этапа.
     * @return true, если действие относится к одной стороне
     */
    public boolean bySide() {
        return bySide;
    }

    /** {@return допускает ли этап незакрытое управление захваченным замком} */
    public boolean allowsPendingCastle() {
        return this == PICKUP || this == CASTLE_PRODUCTION;
    }

    /** {@return признак прекращения игровых действий, в том числе до закрытия итога} */
    public boolean terminal() {
        return this == VICTORY || this == OBSERVATION_END || this == CLOSED;
    }
}
