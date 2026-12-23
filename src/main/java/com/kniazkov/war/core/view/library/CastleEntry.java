package com.kniazkov.war.core.view.library;

import com.kniazkov.war.core.bonus.Bonus;
import java.util.Objects;
import java.util.Optional;

/**
 * Запись справочника о нейтральном замке. Налог и текущее содержимое мешка сюда не входят.
 *
 * @param artifact артефакт при создании карты или пустое значение для прочерка в справочнике
 */
public record CastleEntry(Optional<Bonus> artifact) {
    /**
     * Проверяет наличие сведений об артефакте.
     *
     * @throws NullPointerException если поле не задано
     */
    public CastleEntry {
        Objects.requireNonNull(artifact, "artifact");
    }
}
