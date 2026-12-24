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
        System.out.println("WL " + version());
    }

    static String version() {
        return Objects.requireNonNullElse(Main.class.getPackage().getImplementationVersion(), "dev");
    }
}
