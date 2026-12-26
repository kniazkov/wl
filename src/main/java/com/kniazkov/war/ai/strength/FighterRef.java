package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Comparator;
import java.util.Objects;

/** Ссылка на бойца: действительный номер, открытый значок или условное пополнение. */
public sealed interface FighterRef {
    /** Детерминированный порядок суммирования вкладов. */
    Comparator<FighterRef> ORDER = Comparator.comparingInt(FighterRef::kind)
            .thenComparing(FighterRef::site, Cell.ROW_ORDER).thenComparing(FighterRef::sourceAction)
            .thenComparingLong(FighterRef::number).thenComparingInt(FighterRef::ordinal)
            .thenComparing(FighterRef::code);

    /**
     * Известный номер собственного воина.
     * @param id постоянный номер в партии
     */
    record Own(UnitId id) implements FighterRef {
        /** Проверяет наличие номера. */
        public Own {
            Objects.requireNonNull(id, "id");
        }
    }

    /**
     * Номер видимого значка в одном снимке. Это не идентификатор противника в партии.
     * @param cell клетка поля или верхняя левая клетка гарнизона
     * @param slot индекс значка с нуля в видимом составе
     * @param type видимый тип
     */
    record Visible(Cell cell, int slot, UnitType type) implements FighterRef {
        /** Проверяет неизменяемую ссылку на значок. */
        public Visible {
            Objects.requireNonNull(cell, "cell");
            Objects.requireNonNull(type, "type");
            if (slot < 0) {
                throw new IllegalArgumentException("Отрицательный индекс значка");
            }
        }
    }

    /**
     * Локальная ссылка на новое пополнение одной условной ветви.
     * @param source каноническая клетка источника
     * @param action вид действия, создавшего бойца
     * @param occurrence номер повторения этого действия у источника с нуля
     * @param ordinal номер бойца в результате действия с нуля
     * @param type условный тип, различающий альтернативные исходы
     */
    record Recruited(Cell source, Arrival action, int occurrence, int ordinal, UnitType type) implements FighterRef {
        /** Проверяет происхождение без обращения к настоящей партии. */
        public Recruited {
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(action, "action");
            Objects.requireNonNull(type, "type");
            if (occurrence < 0 || ordinal < 0) {
                throw new IllegalArgumentException("Отрицательный номер условного пополнения");
            }
        }
    }

    /** Возможные источники новых локальных бойцов; сами правила их создания вызываются отдельно. */
    enum Arrival {
        /** Награда за обследование руин. */
        RUINS_REWARD,
        /** Воины, выпущенные городом. */
        PRODUCTION,
        /** Рыцарь, поступивший на службу. */
        HIRE
    }

    /**
     * Устойчивый ключ во всех канонических планах, независимо от локального номера модели.
     * @return запись происхождения
     */
    default String canonicalKey() {
        return switch (this) {
            case Own own -> "own:" + own.id().value();
            case Visible seen -> "visible:" + coordinates(seen.cell()) + ":" + seen.slot()
                    + ":" + seen.type().code();
            case Recruited recruit -> "recruited:" + coordinates(recruit.source()) + ":" + recruit.action()
                    + ":" + recruit.occurrence() + ":" + recruit.ordinal() + ":" + recruit.type().code();
        };
    }

    private int kind() {
        return switch (this) {
            case Own ignored -> 0;
            case Visible ignored -> 1;
            case Recruited ignored -> 2;
        };
    }

    private long number() {
        return switch (this) {
            case Own known -> known.id().value();
            case Visible seen -> seen.slot();
            case Recruited recruit -> recruit.occurrence();
        };
    }

    private Cell site() {
        return switch (this) {
            case Own ignored -> new Cell(0, 0);
            case Visible seen -> seen.cell();
            case Recruited recruit -> recruit.source();
        };
    }

    private String sourceAction() {
        return this instanceof Recruited recruit ? recruit.action().name() : "";
    }

    private int ordinal() {
        return this instanceof Recruited recruit ? recruit.ordinal() : 0;
    }

    private String code() {
        return switch (this) {
            case Own ignored -> "";
            case Visible seen -> seen.type().code();
            case Recruited recruit -> recruit.type().code();
        };
    }

    private static String coordinates(Cell cell) {
        return cell.x() + "," + cell.y();
    }
}
