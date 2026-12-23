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
    /** Принимать приказы до конца хода стороны. */
    ORDERS(true),
    /** Завершить производство всех замков в конце текущего раунда. */
    PRODUCTION(false);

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
}
