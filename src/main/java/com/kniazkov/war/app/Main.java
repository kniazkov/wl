package com.kniazkov.war.app;

import java.util.Objects;

/**
 * Точка входа в приложение. На этапе сборки каркаса выводит версию из манифеста JAR.
 */
public final class Main {
    private Main() {
    }

    /**
     * Выводит обозначение сборки. При запуске из IDE манифест может отсутствовать.
     *
     * @param args аргументы командной строки, зарезервированные для запуска игры
     */
    public static void main(String[] args) {
        String version = Main.class.getPackage().getImplementationVersion();
        System.out.println("WL " + Objects.requireNonNullElse(version, "dev"));
    }
}
