package com.kniazkov.war.core.command;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Одно задание на обычное движение. Порядок участников берём из стека перед действием.
 * Приказ в партии определяют вместе сторона и номер. Каждая сторона ведёт свою нумерацию.
 * Совпадение маршрутов у двух заданий сохраняет их независимость.
 *
 * @param sequence номер назначения у этой стороны, начиная с единицы
 * @param issuer сторона, назначившая задание своим воинам
 * @param members номера воинов, идущих вместе
 * @param route рассчитанный путь без исходной клетки, включая цель
 * @param cursor индекс следующего шага
 * @param goal назначение и состояние подтверждения
 */
public record MoveOrder(long sequence, Side issuer, Set<UnitId> members, List<Cell> route, int cursor,
                        OrderGoal goal) {
    /**
     * Задаёт обычный маршрут без преследования или посадки.
     * @param sequence номер назначения
     * @param issuer отправитель
     * @param members состав отряда
     * @param route путь
     * @param cursor следующий шаг
     */
    public MoveOrder(long sequence, Side issuer, Set<UnitId> members, List<Cell> route, int cursor) {
        this(sequence, issuer, members, route, cursor, OrderGoal.TRAVEL);
    }

    /**
     * Фиксирует состав группы и маршрут до завершения или замены задания.
     *
     * @throws IllegalArgumentException если нарушены границы состава, номера или следующего шага
     */
    public MoveOrder {
        Objects.requireNonNull(issuer, "issuer");
        Objects.requireNonNull(goal, "goal");
        members = Set.copyOf(members);
        route = List.copyOf(route);
        if (sequence < 1 || members.isEmpty() || members.size() > UnitStack.FIELD_LIMIT) {
            throw new IllegalArgumentException("Недопустимый номер или состав задания");
        }
        if (goal.awaiting() && cursor != route.size() - 1) {
            throw new IllegalArgumentException("Подтверждают только последний шаг");
        }
        if (cursor < 0 || cursor >= route.size()) {
            throw new IllegalArgumentException("У задания нет следующего шага " + cursor);
        }
    }

    /** {@return следующая клетка рассчитанного пути} */
    public Cell nextStep() {
        return route.get(cursor);
    }

    /** {@return конечная клетка маршрута} */
    public Cell destination() {
        return route.getLast();
    }
}
