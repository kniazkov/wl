package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;
import java.util.EnumMap;
import java.util.List;

import static com.kniazkov.war.ui.map.Camera.MINI;

/** Кнопки карты с доступностью по фазе и текущему выделению. */
record SidePanel(long number, Squad squad, Orders orders, Runnable menu, Runnable home, Runnable finish) {
    void draw(Sheet sheet, MapState state, Playback playback) {
        if (state.player().key().spectator()) {
            return;
        }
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

    void watch(Sheet sheet, MapState state, Playback playback) {
        int x = sheet.width() - 272;
        int y = sheet.height() - 174;
        header(sheet, state, x, y, playback.fighting());
        sheet.button(new Rectangle(x, y, 82, 36), sheet.text("menu"), Style.NORMAL, menu);
        sheet.button(new Rectangle(x + 88, y, 93, 36), sheet.text(playback.held() ? "play" : "pause"),
                Style.of(playback.held()), playback::toggle);
        sheet.button(new Rectangle(x + 187, y, 69, 36), playback.tempo(), Style.NORMAL, playback::faster);
        standings(sheet, state, x, y + 40);
        button(sheet, x, y + 128, "homeShort", state.player().inspection().startingCastle().isPresent(), home);
        button(sheet, x + 131, y + 128, "finish", true, finish);
    }

    private void standings(Sheet sheet, MapState state, int x, int y) {
        var view = state.player().inspection();
        var counts = new EnumMap<Side, Integer>(Side.class);
        for (var castle : view.map().objects(MapObject.Type.CASTLE)) {
            if (view.ownerAt(castle.origin()).orElseThrow() instanceof Side side) {
                counts.merge(side, 1, Integer::sum);
            }
        }
        var g = sheet.pen();
        g.setColor(Ink.MUTED);
        sheet.center(sheet.text("castles"), new Rectangle(x, y, MINI, 16), new Font(Font.SANS_SERIF, Font.BOLD, 13));
        int index = 0;
        for (var entry : counts.entrySet()) {
            int left = x + index % 2 * 132;
            int base = y + 31 + index / 2 * 17;
            var side = entry.getKey();
            var color = state.active().filter(side::equals).isPresent() ? Ink.GOLD : Ink.IVORY;
            g.setColor(Ink.flag(side));
            g.fillRoundRect(left, base - 10, 11, 11, 3, 3);
            g.setColor(Ink.MUTED);
            g.drawRoundRect(left, base - 10, 11, 11, 3, 3);
            Ink.label(g, sheet.text("side." + side), left + 16, base, 12, color);
            String total = entry.getValue().toString();
            Ink.label(g, total, left + 123 - g.getFontMetrics().stringWidth(total), base, 12, color);
            index++;
        }
    }

    private void header(Sheet sheet, MapState state, int x, int y, boolean fighting) {
        var g = sheet.pen();
        if (y >= 503 && !fighting) {
            hints(sheet, state, x, y);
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

    private void hints(Sheet sheet, MapState state, int x, int y) {
        sheet.pen().setColor(Ink.MUTED);
        sheet.center(sheet.text("viewer", number), new Rectangle(x, 399, MINI, 28),
                new Font(Font.SERIF, Font.BOLD, 18));
        String hint = state.observing() ? "stage.OBSERVING" : squad.selected() ? "moveHint" : "selectHint";
        var font = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
        sheet.center(sheet.text(hint), new Rectangle(x, 435, MINI, 26), font);
        String help = state.player().key().spectator() ? "pauseHint" : "rightHint";
        sheet.center(sheet.text(help), new Rectangle(x, 460, MINI, 26), font);
        if (y >= 545) {
            sheet.center(sheet.text("panHint"), new Rectangle(x, 485, MINI, 26), font);
        }
    }

    void finances(Sheet sheet, int width, MapState state) {
        var g = sheet.pen();
        var forecast = state.forecast();
        long gold = state.gold();
        String round = sheet.text("round") + " " + state.player().round();
        var amounts = state.player().key().spectator() ? List.of(sheet.text("stage.OBSERVING"), round)
                : List.of(round, "● " + gold,
                "▦ +" + forecast.taxes(), "♞ −" + forecast.salaries(), "Σ " + String.format("%+d", forecast.balance()));
        boolean danger = !state.player().key().spectator() && forecast.shortfall(gold);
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
            g.setColor(i == amounts.size() - 1 && danger ? Color.RED : Ink.NIGHT);
            g.drawString(amount, x, 31);
            x -= 20;
        }
    }

    private void button(Sheet sheet, int x, int y, String key, boolean enabled, Runnable action) {
        sheet.button(new Rectangle(x, y, 125, 36), sheet.text(key), enabled ? Style.NORMAL : Style.DISABLED, action);
    }
}
