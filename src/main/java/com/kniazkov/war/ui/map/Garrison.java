package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.ui.desk.Ink;
import com.kniazkov.war.ui.desk.Sheet;
import com.kniazkov.war.ui.desk.Sheet.Style;
import java.awt.Rectangle;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Выбор походного отряда из большого гарнизона. */
final class Garrison implements Popup {
    private final List<Unit> all;
    private final Set<UnitId> chosen = new HashSet<>();
    private final Consumer<List<Unit>> select;
    private final Runnable cancel;

    Garrison(List<Unit> all, Consumer<List<Unit>> select, Runnable cancel) {
        this.all = all;
        this.select = select;
        this.cancel = cancel;
    }

    @Override
    public void draw(Sheet sheet) {
        var box = Popup.frame(sheet, 848, 502, sheet.text("garrison"), cancel);
        UnitCards.draw(sheet, new Rectangle(box.x + 8, box.y + 48, 832, 384), all, chosen, this::toggle);
        boolean valid = !chosen.isEmpty() && chosen.size() <= 8;
        Ink.label(sheet.pen(), chosen.size() + "/8", box.x + 272, box.y + 475, 22, valid ? Ink.GOLD : Ink.CORAL);
        sheet.button(new Rectangle(box.x + 336, box.y + 444, 198, 42), sheet.text("choose"),
                valid ? Style.SELECTED : Style.DISABLED,
                () -> select.accept(all.stream().filter(u -> chosen.contains(u.id())).toList()));
    }

    private void toggle(Unit unit) {
        if (!chosen.remove(unit.id())) {
            chosen.add(unit.id());
        }
    }

    @Override
    public void back() {
        cancel.run();
    }
}
