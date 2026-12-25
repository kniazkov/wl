package com.kniazkov.war.app;

import com.kniazkov.war.ui.desk.GamePanel;
import java.awt.EventQueue;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowEvent;
import java.util.Arrays;
import javax.swing.JFrame;

/** Проверка запуска окна из собранного JAR под виртуальным дисплеем Linux. */
public final class WindowLaunch {
    private WindowLaunch() {
    }

    /**
     * Запускает обычную точку входа, проверяет размеры и посылает системный запрос на закрытие.
     * @param args пустой список аргументов
     * @throws Exception если запуск или завершение не удались
     */
    public static void main(String[] args) throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            throw new IllegalStateException("Нет дисплея для проверки окна");
        }
        Main.main(args);
        EventQueue.invokeAndWait(WindowLaunch::check);
    }

    private static void check() {
        var frame = (JFrame) Arrays.stream(Frame.getFrames()).filter(Frame::isShowing).findFirst().orElseThrow();
        try {
            var panel = (GamePanel) frame.getContentPane();
            if (panel.getWidth() < 1152 || panel.getHeight() < 600) {
                throw new IllegalStateException("Окно меньше минимального размера");
            }
            panel.paintImmediately(0, 0, panel.getWidth(), panel.getHeight());
        } finally {
            frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING));
        }
    }
}
