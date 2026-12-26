package com.kniazkov.war.ai.peaceful;

/**
 * Один фактически проверенный кандидат с точным переходом или отрицательным результатом.
 * @param action переоцениваемый дескриптор
 * @param evaluation итог проверки на исходной ветви
 */
public record PeacefulAttempt(PeacefulAction action, PeacefulEvaluation evaluation) {
}
