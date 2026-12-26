package com.kniazkov.war.ai.peaceful;

import java.util.Objects;

/**
 * Ограниченный генератор небоевых предложений на одной условной ветви.
 * @param catalog запрос структурного каталога
 * @param budget квоты точных replay
 */
public record PeacefulQuery(PeacefulCatalogQuery catalog, PeacefulBudget budget) {
    /** Фиксирует обе независимые стадии ограничения. */
    public PeacefulQuery {
        Objects.requireNonNull(catalog);
        Objects.requireNonNull(budget);
    }
}
