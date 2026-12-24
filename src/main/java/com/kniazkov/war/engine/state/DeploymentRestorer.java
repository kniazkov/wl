package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Собирает индексы из сохранённых данных без перемещения войск или захвата замков. */
public final class DeploymentRestorer {
    private DeploymentRestorer() {
    }

    /**
     * Сохраняет порядок равноценных рыцарей и независимый порядок захвата замков.
     * @param units все живые воины партии
     * @param groups номера воинов в порядке строя для каждой занятой клетки
     * @param castles состояния замков по их верхним левым клеткам
     * @param captures порядок владения замками по сторонам
     * @return размещение для последующей проверки в составе мира
     * @throws IllegalArgumentException если состав стека или порядок захвата неверен
     */
    public static Deployment restore(UnitRegistry units, Map<Cell, List<UnitId>> groups,
                                     Map<Cell, CastleState> castles, Map<Side, List<Cell>> captures) {
        var locations = new HashMap<UnitId, Cell>();
        var stacks = new HashMap<Cell, UnitStack>();
        groups.forEach((site, members) -> {
            if (members.isEmpty()) {
                throw new IllegalArgumentException("Пустой стек " + site);
            }
            var stack = units.orderedStack(members);
            if (!stack.members().equals(members)) {
                throw new IllegalArgumentException("Неверный порядок стека " + site);
            }
            stacks.put(site, stack);
            for (UnitId id : members) {
                if (locations.put(id, site) != null) {
                    throw new IllegalArgumentException("Воин размещён дважды " + id);
                }
            }
        });
        var forts = Ownership.EMPTY.castles().rebuild(castles);
        var order = new CastleOrder(captures);
        order.validate(forts);
        var ownership = new Ownership(forts, sites(castles, CastleState::owner),
                sites(stacks, UnitStack::owner), order);
        return new Deployment(PagedIndex.<UnitStack>byCell().rebuild(stacks),
                PagedIndex.<Cell>byUnit().rebuild(locations), ownership);
    }

    private static <T> SideIndex<Cell, Cell> sites(Map<Cell, T> sites, Function<T, Owner> owner) {
        var grouped = new EnumMap<Side, Map<Cell, Cell>>(Side.class);
        sites.forEach((cell, site) -> {
            if (owner.apply(site) instanceof Side side) {
                grouped.computeIfAbsent(side, ignored -> new HashMap<>()).put(cell, cell);
            }
        });
        return new SideIndex<Cell, Cell>(PagedIndex.byCell()).rebuild(grouped);
    }
}
