package com.kniazkov.war.ai.defense;

import java.util.List;

/**
 * Один совместимый вариант обороны всех заданных городов при неизменной обстановке.
 * @param reinforcements выбранные подкрепления
 * @param garrisons составы на моменты указанных ударов, включая места отправления резервов
 */
public record DefenseVariant(List<Reinforcement> reinforcements, List<Garrison> garrisons) {
    /** Сохраняет состав варианта независимо от коллекций планировщика. */
    public DefenseVariant {
        reinforcements = List.copyOf(reinforcements);
        garrisons = List.copyOf(garrisons);
    }
}
