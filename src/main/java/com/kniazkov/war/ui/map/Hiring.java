package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.RecruitmentCommand;
import com.kniazkov.war.core.view.RecruitmentView;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Rectangle;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** Замок виден до оплаты. Отказ и согласие требуют явного выбора кнопки. */
record Hiring(RecruitmentView hire, Camera camera, Consumer<Command> send) implements Popup {
    @Override
    public void back() {
        if (hire instanceof RecruitmentView.Arrivals) {
            send.accept(RecruitmentCommand.CLOSE_ARRIVALS);
        }
    }

    @Override
    public void draw(Sheet sheet) {
        var site = hire.castle();
        int y = camera.beside(site, 152);
        if (hire instanceof RecruitmentView.Offer offer) {
            var box = Popup.frame(sheet, 540, 152, sheet.text("recruit"), null, y);
            Popup.line(sheet, sheet.text("townTitle", site.x(), site.y()), box, 48);
            sheet.button(new Rectangle(box.x + 20, y + 89, 242, 43), sheet.text("declineHire"), Style.NORMAL,
                    () -> send.accept(RecruitmentCommand.DECLINE));
            sheet.button(new Rectangle(box.x + 277, y + 89, 242, 43), sheet.text("acceptHire", offer.price()),
                    Style.SELECTED, () -> send.accept(RecruitmentCommand.ACCEPT));
        } else if (hire instanceof RecruitmentView.Arrivals arrivals) {
            var box = Popup.frame(sheet, 540, 152, sheet.text("arrival"), null, y);
            Popup.line(sheet, arrivals.units().stream().map(type -> sheet.text("unit." + type.code()))
                    .collect(Collectors.joining(", ")), box, 48);
            sheet.button(new Rectangle(box.x + 151, y + 89, 238, 43), sheet.text("close"), Style.SELECTED, this::back);
        }
    }
}
