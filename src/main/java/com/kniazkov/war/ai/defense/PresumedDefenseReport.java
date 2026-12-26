package com.kniazkov.war.ai.defense;

/**
 * Составы обороны, привязанные к конкретной условной ветви и её лимиту.
 * @param query исходный запрос
 * @param report базовый гарнизон и независимые кандидаты
 */
public record PresumedDefenseReport(PresumedDefenseQuery query, DefenseReport report) {
}
