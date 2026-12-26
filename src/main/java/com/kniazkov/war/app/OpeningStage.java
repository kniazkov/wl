package com.kniazkov.war.app;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.ui.menu.ProgressStatus;
import java.util.Arrays;

/** Точные номера работ в очереди первого раунда, включая возобновление сохранения. */
final class OpeningStage {
    private OpeningStage() {
    }

    static ProgressStatus of(GameState game) {
        return switch (game.turn().phase()) {
            case PAYROLL -> bySide(game, "progress.payroll");
            case MOVEMENT -> ProgressStatus.counted("progress.movement", 0, 1);
            case ASSESSMENT -> bySide(game, "progress.assessment");
            case RECRUITMENT -> bySide(game, "progress.recruitment");
            default -> throw new IllegalArgumentException("Не этап открытия партии");
        };
    }

    private static ProgressStatus bySide(GameState game, String key) {
        var snapshot = game.snapshot();
        var side = game.turn().side().orElseThrow();
        var participants = Arrays.stream(Side.values())
                .filter(snapshot.world().deployment().castleOwners()::contains)
                .filter(color -> game.turn().phase() != TurnPhase.ASSESSMENT || !snapshot.isHuman(color))
                .toList();
        return ProgressStatus.counted(key, participants.indexOf(side), participants.size());
    }
}
