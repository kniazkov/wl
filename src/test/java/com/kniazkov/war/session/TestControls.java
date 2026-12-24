package com.kniazkov.war.session;

import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.ui.input.CommandControls;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Состояние игровых кнопок и сообщения о недопустимых командах в тестовом интерфейсе. */
final class TestControls implements CommandControls {
    private final List<RejectionReason> rejections = new ArrayList<>();
    private boolean blocked;
    private int releases;

    @Override
    public void commandsBlocked(boolean value) {
        assertNotEquals(blocked, value);
        blocked = value;
        if (!blocked) {
            releases++;
        }
    }

    @Override
    public void showRejection(RejectionReason reason) {
        assertTrue(blocked);
        rejections.add(reason);
    }

    boolean blocked() {
        return blocked;
    }

    int releases() {
        return releases;
    }

    List<RejectionReason> rejections() {
        return List.copyOf(rejections);
    }
}
