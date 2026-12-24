package com.kniazkov.war.session.archive;

import java.io.IOException;

/** Для чтения формата или правил требуется другая версия игры. */
public final class UnsupportedSaveException extends IOException {
    private static final long serialVersionUID = 1L;
    /** Версия приложения из общего заголовка файла. */
    private final String application;

    UnsupportedSaveException(String application, int format, int rules) {
        this(application, format, rules, null);
    }

    UnsupportedSaveException(String application, int format, int rules, Throwable cause) {
        super("Неподдерживаемая версия формата " + format + " или правил " + rules, cause);
        this.application = application;
    }

    /** {@return версия приложения, записавшего неподдерживаемый файл} */
    public String application() {
        return application;
    }
}
