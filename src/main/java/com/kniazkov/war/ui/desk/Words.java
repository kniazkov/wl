package com.kniazkov.war.ui.desk;

import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

/** Переводы для одного кадра. Новые языки перечисляются в languages.properties. */
public final class Words {
    private static final ResourceBundle LANGUAGES = ResourceBundle.getBundle("wl.languages", Locale.ROOT);
    private final ResourceBundle bundle;

    /**
     * Выбирает словарь из JAR независимо от языка рабочего стола.
     * @param language код языка
     */
    public Words(String language) {
        bundle = ResourceBundle.getBundle("wl.menu", Locale.forLanguageTag(language));
    }

    /** {@return доступные языки, начиная с русского} */
    public static List<String> languages() {
        return List.of(LANGUAGES.getString("codes").split(","));
    }

    /**
     * Подставляет числа и имена в переведённую строку.
     * @param key имя надписи
     * @param values значения для подстановки
     * @return надпись на выбранном языке
     */
    public String text(String key, Object... values) {
        return bundle.getString(key).formatted(values);
    }

    /**
     * Возвращает собственное название языка.
     * @param code код языка
     * @return название в переключателе
     */
    public static String language(String code) {
        return LANGUAGES.getString(code);
    }
}
