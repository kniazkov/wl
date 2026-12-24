package com.kniazkov.war.core.command;

/**
 * Неизменяемое описание действия игрока. Человек и ИИ используют одни и те же команды.
 * Сеанс и сторону задаёт ключ позиции в запросе. Допустимость действия проверяет ядро.
 */
public sealed interface Command permits CancelOrder, EndTurn, RecruitmentCommand, CastleCommand,
        BonusCommand, FieldCommand, GameCommand {
}
