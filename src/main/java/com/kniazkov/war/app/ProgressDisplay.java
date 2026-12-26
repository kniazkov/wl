package com.kniazkov.war.app;

import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.menu.ProgressPage;
import com.kniazkov.war.ui.menu.ProgressStatus;

/** Отдельная страница и почтовый ящик для одного запуска; при смене запуска старые события отбрасываются. */
final class ProgressDisplay {
    private final GamePanel panel;
    private final ProgressPage page;
    private final ProgressMailbox mailbox;

    ProgressDisplay(GamePanel panel, String title, ProgressStatus initial, Runnable cancel) {
        this.panel = panel;
        page = new ProgressPage(title, initial, cancel);
        mailbox = new ProgressMailbox(value -> {
            page.update(value);
            panel.repaint();
        });
    }

    void show() {
        panel.showPage(page);
    }

    void offer(ProgressStatus value) {
        mailbox.offer(value);
    }

    ProgressStatus status() {
        return page.status();
    }

    void discard() {
        mailbox.discard();
    }
}
