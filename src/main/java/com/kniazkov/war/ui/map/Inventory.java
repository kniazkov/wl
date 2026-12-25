package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.BonusCommand.Direction;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Rectangle;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** По одному экземпляру между выбранным рыцарем и мешком. Индексы относятся к показанной позиции. */
final class Inventory implements Popup {
    private final Consumer<BonusCommand> send;
    private final Runnable close;
    private final boolean single;
    private final List<Unit> knights;
    private final List<Bonus> bag;
    private int index;
    private int page;

    Inventory(List<Unit> knights, List<Bonus> bag, boolean pending, Consumer<BonusCommand> send, Runnable close) {
        this.knights = knights;
        this.bag = bag;
        this.send = send;
        this.close = close;
        single = pending && knights.size() == 1;
    }

    @Override
    public void back() {
        close.run();
    }

    @Override
    public void draw(Sheet sheet) {
        var box = Popup.frame(sheet, 632, 478, sheet.text("knights"), close);
        var unit = knights.get(index);
        Popup.line(sheet, sheet.text("knightNumber", unit.id().value(), index + 1, knights.size()), box, 48);
        if (knights.size() > 1) {
            sheet.button(new Rectangle(box.x + 24, box.y + 46, 60, 33), "←", Style.NORMAL, () -> switchBy(-1));
            sheet.button(new Rectangle(box.x + 546, box.y + 46, 60, 33), "→", Style.NORMAL, () -> switchBy(1));
        }
        Popup.line(sheet, sheet.text("inventoryHelp"), box, 84);
        column(sheet, new Rectangle(box.x + 21, box.y + 120, 290, 34), unit.bonuses(), Direction.DROP);
        column(sheet, new Rectangle(box.x + 321, box.y + 120, 290, 34), bag, Direction.PICK_UP);
        int y = box.y + 418;
        if (single) {
            sheet.button(new Rectangle(box.x + 322, y, 288, 41), sheet.text("takeAll"), Style.SELECTED,
                    () -> send.accept(BonusCommand.Answer.TAKE_ALL));
        }
        sheet.button(new Rectangle(box.x + 21, y, 289, 41), sheet.text("close"), Style.NORMAL, close);
        int length = Math.max(unit.bonuses().size(), bag.size());
        if (length > 7) {
            sheet.button(new Rectangle(box.x + 207, y - 43, 216, 32), sheet.text("page", page + 1, (length + 6) / 7),
                    Style.NORMAL, () -> page = (page + 1) % ((length + 6) / 7));
        }
    }

    void reselect(Inventory previous) {
        var selected = previous.knights.get(previous.index).id();
        for (int i = 0; i < knights.size(); i++) {
            if (knights.get(i).id().equals(selected)) {
                index = i;
                int length = Math.max(knights.get(i).bonuses().size(), bag.size());
                page = Math.min(previous.page, Math.max(0, length - 1) / 7);
                return;
            }
        }
    }

    private void switchBy(int by) {
        index = Math.floorMod(index + by, knights.size());
        page = 0;
    }

    private void column(Sheet sheet, Rectangle box, List<Bonus> items, Direction direction) {
        for (int i = 0; i < 7 && page * 7 + i < items.size(); i++) {
            int at = page * 7 + i;
            String name = sheet.text("bonus." + items.get(at));
            var area = new Rectangle(box.x, box.y + i * 36, box.width, box.height);
            sheet.button(area, name, single ? Style.DISABLED : Style.NORMAL,
                    () -> send.accept(new BonusCommand.Transfer(knights.get(index).id(), direction, Set.of(at))));
        }
    }
}
