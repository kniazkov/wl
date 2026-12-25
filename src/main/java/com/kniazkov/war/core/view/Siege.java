package com.kniazkov.war.core.view;

/**
 * Открытая своей стороне история противостояния у одного замка.
 * @param began раунд первого контакта с гарнизоном
 * @param seen последний раунд контакта или штурма
 * @param repulses число последовательных атак без потерь у защитников
 */
public record Siege(int began, int seen, int repulses) {
    /** Проверяет последовательность дат и число отражённых атак. */
    public Siege {
        if (began < 1 || seen < began || repulses < 0) {
            throw new IllegalArgumentException("Неверная история осады");
        }
    }

    /**
     * {@return число полных раундов без захвата замка}
     * @param round текущий раунд
     */
    public int elapsed(int round) {
        return round - began;
    }
}
