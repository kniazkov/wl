package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.CastleProductionView;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Rectangle;
import java.util.Optional;
import java.util.function.Consumer;

/** Ручное открытие и захват замка отличаются только действием при закрытии. */
record Workshop(CastleProductionView town, Consumer<CastleCommand> send, Runnable close) implements Popup {
    @Override
    public void back() {
        close.run();
    }

    @Override
    public void draw(Sheet sheet) {
        int rows = (town.products().size() + 1) / 2;
        var box = Popup.frame(sheet, 676, 251 + rows * 54, sheet.text("townTitle", town.castle().x(),
                town.castle().y()), close);
        Popup.line(sheet, sheet.text("fort", town.fortification()) + "    ·    " + sheet.text("taxes", town.tax())
                + "    ·    " + sheet.text("treasury", town.gold()), box, 47);
        var status = town.order().map(order -> sheet.text("making", sheet.text("unit." + order.type().code()),
                order.remainingRounds())).orElseGet(() -> sheet.text("idle"));
        Popup.line(sheet, town.productionBlocked() ? sheet.text("productionBlocked") : status, box, 81);
        for (int i = 0; i < town.products().size(); i++) {
            var product = town.products().get(i);
            var area = new Rectangle(box.x + 18 + i % 2 * 325, box.y + 123 + i / 2 * 54, 314, 45);
            boolean selected = town.order().filter(order -> order.type() == product).isPresent();
            String caption = sheet.text("product", sheet.text("unit." + product.code()),
                    product.productionTime().orElseThrow(), product.strength(), product.salary());
            sheet.button(area, caption, town.productionBlocked() ? Style.DISABLED : Style.of(selected),
                    () -> order(Optional.of(product)));
        }
        actions(sheet, box);
    }

    private void actions(Sheet sheet, Rectangle box) {
        int y = box.y + box.height - 118;
        String cost = town.upgradeCost().isPresent() ? String.valueOf(town.upgradeCost().getAsInt()) : "—";
        sheet.button(new Rectangle(box.x + 18, y, 314, 42), sheet.text("haltProduction"),
                town.order().isEmpty() ? Style.DISABLED : Style.NORMAL, () -> order(Optional.empty()));
        sheet.button(new Rectangle(box.x + 343, y, 314, 42), sheet.text("upgradeFort", cost),
                town.canUpgrade() ? Style.NORMAL : Style.DISABLED,
                () -> send.accept(new CastleCommand.Upgrade(town.castle())));
        sheet.button(new Rectangle(box.x + 214, y + 56, 248, 44), sheet.text("close"), Style.SELECTED, close);
    }

    private void order(Optional<UnitType> type) {
        send.accept(new CastleCommand.Production(town.castle(), type, false));
    }
}
