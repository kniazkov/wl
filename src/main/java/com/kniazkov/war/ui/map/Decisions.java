package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.ruins.BonusReward;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.view.CastleProductionView;
import com.kniazkov.war.core.view.MessageView;
import com.kniazkov.war.core.view.PendingDecision;
import com.kniazkov.war.core.view.PickupView;
import com.kniazkov.war.core.view.RecruitmentView;
import com.kniazkov.war.ui.desk.Sheet;
import java.util.function.Consumer;
import java.util.function.Function;

/** Восстанавливает обязательное окно из сохранённой позиции без повторного выполнения действия. */
record Decisions(Camera camera, Consumer<Command> send) {
    Popup open(PendingDecision pending) {
        return switch (pending) {
            case PickupView pickup -> {
                camera.move(pickup.cell());
                yield new Inventory(pickup.knights(), pickup.bonuses(), true, send::accept,
                        () -> send.accept(BonusCommand.Answer.CLOSE));
            }
            case CastleProductionView town -> {
                camera.move(town.castle());
                yield new Workshop(town, send::accept, () -> send.accept(CastleCommand.Close.INSTANCE));
            }
            case RecruitmentView hire -> recruit(hire);
            case MessageView info -> message(info);
        };
    }

    private Popup recruit(RecruitmentView hire) {
        camera.move(hire.castle());
        return new Hiring(hire, camera, send);
    }

    private Popup message(MessageView info) {
        return switch (info) {
            case MessageView.Production production -> {
                var request = production.notice().request();
                var cell = request.castle();
                camera.move(cell);
                yield notice("release." + production.notice().kind(), s -> s.text("atCastle",
                        s.text("unit." + request.type().code()), cell.x(), cell.y()),
                        GameCommand.CLOSE_PRODUCTION_NOTICE);
            }
            case MessageView.Reward reward -> {
                camera.move(reward.site());
                yield notice("reward", s -> reward(s, reward), GameCommand.CLOSE_REWARD);
            }
            case MessageView.Desertion report -> notice("desertion",
                    s -> s.text("deserted", report.losses().size()), GameCommand.CLOSE_DESERTION_NOTICE);
            case MessageView.Observation ignored -> new Popup.Question("defeat", s -> s.text("observeQuestion"),
                    "observe", () -> send.accept(GameCommand.OBSERVE), "finish", () -> send.accept(GameCommand.FINISH));
            case MessageView.Victory victory -> notice("finalRound",
                    s -> s.text("winner", s.text("side." + victory.winner())), GameCommand.FINISH);
        };
    }

    private String reward(Sheet sheet, MessageView.Reward prize) {
        return switch (prize.reward()) {
            case GoldReward gold -> sheet.text("treasury", gold.amount());
            case BonusReward item -> sheet.text("bonus." + item.bonus());
            case UnitsReward group -> sheet.text("unit." + group.type().code()) + " × " + prize.joined();
        };
    }

    private Popup notice(String title, Function<Sheet, String> text, Command answer) {
        return new Popup.Question(title, text, "close", () -> send.accept(answer), "", null);
    }
}
