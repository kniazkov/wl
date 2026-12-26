package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.IndexedGeometry;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.Computation;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.RuinsInspectionView;

/** Только неизменяемые публичные факты владельца и охраны для одной проекции P07. */
final class FleetObstacles {
    private static final int UNKNOWN = -1;
    private static final int EMPTY = 0;
    private static final int NEUTRAL = 9;
    private static final int OWNER_MASK = 15;
    private static final int GUARDED = 16;
    private final int size;
    private volatile byte[] facts;

    FleetObstacles(Inspection view, IndexedGeometry geometry) {
        size = view.map().size();
        // Читаем ровно прежние общедоступные запросы, в том числе для всех клеток замка.
        // Не выводим пустоту из отсутствия отметки и не читаем состав, приказы или очки.
        var collected = new byte[geometry.count()];
        for (int index = 0; index < collected.length; index++) {
            if (index % size == 0) {
                Computation.checkpoint();
            }
            var cell = geometry.cell(index);
            int value = ownerCode(view.ownerAt(cell).orElse(null));
            if (view.ruins(cell).filter(ruins -> ruins != RuinsInspectionView.TAKEN).isPresent()) {
                value |= GUARDED;
            }
            collected[index] = (byte) value;
        }
        // Не публикуем даже заполненный массив, если исходная операция отменена.
        Computation.checkpoint();
        facts = collected;
    }

    private static int ownerCode(Owner owner) {
        if (owner == null) {
            return EMPTY;
        }
        return owner instanceof Side side ? side.ordinal() + 1 : NEUTRAL;
    }

    boolean hostile(Inspection view, Cell cell, Side side) {
        int value = code(cell);
        if (value == UNKNOWN) {
            return view.ownerAt(cell).filter(owner -> owner != side).isPresent();
        }
        int owner = value & OWNER_MASK;
        return owner != EMPTY && owner != ownerCode(side);
    }

    boolean guarded(Inspection view, Cell cell) {
        int value = code(cell);
        return value == UNKNOWN ? view.ruins(cell).filter(ruins -> ruins != RuinsInspectionView.TAKEN).isPresent()
                : (value & GUARDED) != 0;
    }

    private int code(Cell cell) {
        var snapshot = facts;
        if (snapshot == null || cell == null || !inside(cell)) {
            // Недействительные координаты и завершённая проекция сохраняют старое поведение.
            return UNKNOWN;
        }
        return snapshot[cell.y() * size + cell.x()];
    }

    private boolean inside(Cell cell) {
        return cell.x() >= 0 && cell.y() >= 0 && cell.x() < size && cell.y() < size;
    }

    int retainedBytes() {
        var snapshot = facts;
        return snapshot == null ? 0 : snapshot.length;
    }

    void discard() {
        // Владелец проекции закрывает индекс после завершения работников.
        // Даже при сохранении копии проекции массив больше не удерживается.
        facts = null;
    }
}
