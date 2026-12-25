package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;
import java.util.List;

import static com.kniazkov.war.ui.map.Camera.MINI;

/** Кнопки карты с доступностью по фазе и текущему выделению. */
record SidePanel(long number, Squad squad, Orders orders, Runnable menu, Runnable home, Runnable finish) {
    void draw(Sheet sheet, MapState state, Playback playback) {
        int x = sheet.width() - 272;
        int y = sheet.height() - 174;
        var view = state.player().inspection();
        boolean ready = orders.ready();
        header(sheet, state, x, y, playback.fighting());
        sheet.button(new Rectangle(x, y, 82, 36), sheet.text("menu"), Style.NORMAL, menu);
        sheet.button(new Rectangle(x + 88, y, 93, 36), sheet.text("homeShort"),
                view.startingCastle().isPresent() ? Style.NORMAL : Style.DISABLED, home);
        sheet.button(new Rectangle(x + 187, y, 69, 36), playback.tempo(), Style.NORMAL, playback::faster);
        String go = ready && orders.awaiting().isPresent() ? "confirmGo" : "go";
        button(sheet, x, y + 41, orders.changedGroup() ? "showOrder" : go, ready && !view.ownOrders().isEmpty(),
                orders::go);
        button(sheet, x + 131, y + 41, "cancelOrder", ready && !squad.orders(view).isEmpty(),
                () -> orders.send(new CancelOrder(squad.members())));
        button(sheet, x, y + 82, "knights", ready && !orders.knights().isEmpty(), orders::inventory);
        button(sheet, x + 131, y + 82, "dismiss", ready && squad.selected(), orders::dismiss);
        button(sheet, x, y + 123, "map.CASTLE", ready && state.castles().containsKey(squad.cell()),
                () -> orders.workshop(squad.cell()));
        if (state.observing()) {
            sheet.button(new Rectangle(x + 131, y + 123, 125, 36), sheet.text("finish"), Style.SELECTED, finish);
        } else {
            sheet.button(new Rectangle(x + 131, y + 123, 125, 36), sheet.text("endTurn"),
                    ready ? Style.SELECTED : Style.DISABLED, () -> orders.send(EndTurn.INSTANCE));
        }
    }

    private void header(Sheet sheet, MapState state, int x, int y, boolean fighting) {
        var g = sheet.pen();
        if (y >= 503 && !fighting) {
            g.setColor(Ink.MUTED);
            sheet.center(sheet.text("viewer", number), new Rectangle(x, 399, MINI, 28),
                    new Font(Font.SERIF, Font.BOLD, 18));
            String hint = squad.selected() ? "moveHint" : "selectHint";
            var font = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
            sheet.center(sheet.text(hint), new Rectangle(x, 435, MINI, 26), font);
            sheet.center(sheet.text("rightHint"), new Rectangle(x, 460, MINI, 26), font);
            if (y >= 545) {
                sheet.center(sheet.text("panHint"), new Rectangle(x, 485, MINI, 26), font);
            }
        }
        var active = state.active();
        String title = active.map(side -> sheet.text("turnOf", sheet.text("side." + side)))
                .orElseGet(() -> sheet.text("newRound"));
        if (orders.awaiting().isPresent() && orders.ready()) {
            title = sheet.text(orders.changedGroup() ? "changedGroup" : "awaiting");
        }
        g.setColor(Ink.GOLD);
        sheet.center(title, new Rectangle(x, y - 33, MINI, 28), new Font(Font.SANS_SERIF, Font.BOLD, 16));
    }

    void finances(Sheet sheet, int width, MapState state) {
        var g = sheet.pen();
        var forecast = state.forecast();
        long gold = state.gold();
        var amounts = List.of(sheet.text("round") + " " + state.player().round(), "● " + gold,
                "▦ +" + forecast.taxes(), "♞ −" + forecast.salaries(), "Σ " + String.format("%+d", forecast.balance()));
        int x = width - 20;
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
        for (int i = amounts.size() - 1; i >= 0; i--) {
            String amount = amounts.get(i);
            x -= g.getFontMetrics().stringWidth(amount);
            g.setColor(Ink.IVORY);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    g.drawString(amount, x + dx, 31 + dy);
                }
            }
            g.setColor(i == amounts.size() - 1 && forecast.shortfall(gold) ? Color.RED : Ink.NIGHT);
            g.drawString(amount, x, 31);
            x -= 20;
        }
    }

    private void button(Sheet sheet, int x, int y, String key, boolean enabled, Runnable action) {
        sheet.button(new Rectangle(x, y, 125, 36), sheet.text(key), enabled ? Style.NORMAL : Style.DISABLED, action);
    }
}
