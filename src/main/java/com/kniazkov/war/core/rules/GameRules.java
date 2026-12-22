package com.kniazkov.war.core.rules;

import com.kniazkov.war.core.unit.UnitCatalog;

/**
 * Версия правил, выбранная при создании партии и закреплённая за всеми её позициями.
 */
public enum GameRules {
    /** Первая версия правил. */
    V1(1, UnitCatalog.V1);

    private final int version;
    private final UnitCatalog units;

    GameRules(int version, UnitCatalog units) {
        this.version = version;
        this.units = units;
    }

    /**
     * Выбирает правила для новой партии.
     *
     * @return текущая версия
     */
    public static GameRules current() {
        return V1;
    }

    /**
     * Находит правила, с которыми началась сохранённая партия.
     *
     * @param version номер версии правил из сохранения
     * @return правила указанной версии
     * @throws IllegalArgumentException если версия не поддерживается
     */
    public static GameRules forVersion(int version) {
        for (GameRules rules : values()) {
            if (rules.version == version) {
                return rules;
            }
        }
        throw new IllegalArgumentException("Неподдерживаемая версия правил " + version);
    }

    /**
     * Возвращает постоянный номер версии для сохранения.
     *
     * @return версия правил партии
     */
    public int version() {
        return version;
    }

    /**
     * Возвращает характеристики войск, действующие в партии.
     *
     * @return общий каталог этой версии правил
     */
    public UnitCatalog units() {
        return units;
    }
}
