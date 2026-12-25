package com.kniazkov.war.app;

import com.kniazkov.war.storage.DirectoryBusyException;
import com.kniazkov.war.ui.desk.Preferences;
import com.kniazkov.war.ui.menu.Notice;
import java.awt.EventQueue;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.util.Objects;

/** Запуск настольной версии. Проверка версии не обращается к каталогу данных и графическому экрану. */
public final class Main {
    private Main() {
    }

    /**
     * Открывает профиль и главное меню, если не запрошена версия.
     * @param args без параметров или с единственным параметром --version
     */
    public static void main(String[] args) {
        if (args.length == 1 && "--version".equals(args[0])) {
            System.out.println("WL " + version());
        } else if (GraphicsEnvironment.isHeadless()) {
            System.err.println("WL — для запуска игры нужен графический рабочий стол и полная версия Java 21.");
        } else {
            EventQueue.invokeLater(() -> open(new Window()));
        }
    }

    private static void open(Window window) {
        try {
            var desktop = new Desktop(window, GameProfile.open());
            window.onClose(desktop::close);
            desktop.start();
        } catch (IOException failure) {
            boolean busy = failure instanceof DirectoryBusyException;
            Runnable retry = busy ? null : () -> open(window);
            var reason = Objects.toString(failure.getMessage(), failure.getClass().getSimpleName());
            window.panel().showPage(new Notice(busy ? "busy" : "access", reason,
                    "quit", window::dispose, retry));
            window.configure(Preferences.DEFAULT);
        }
    }

    static String version() {
        return Objects.requireNonNullElse(Main.class.getPackage().getImplementationVersion(), "dev");
    }
}
