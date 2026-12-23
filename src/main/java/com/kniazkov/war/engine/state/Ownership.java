package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Владельцы замков и обратные индексы мест на карте. Каждый замок имеет один ключ.
 * Уход последнего защитника меняет только индекс стеков.
 *
 * @param castles владельцы занятых сторонами замков, остальные замки нейтральны
 * @param castleSites замки каждой стороны, включая пустые
 * @param stackSites клетки полевых стеков и гарнизонов каждой стороны
 */
record Ownership(PagedIndex<Cell, Owner> castles, SideIndex<Cell, Cell> castleSites, SideIndex<Cell, Cell> stackSites) {
    static final Ownership EMPTY = new Ownership(PagedIndex.byCell(), new SideIndex<>(PagedIndex.byCell()),
            new SideIndex<>(PagedIndex.byCell()));

    private static final Comparator<Cell> ROW_ORDER = Comparator.comparingInt(Cell::y).thenComparingInt(Cell::x);

    Owner castleOwner(Cell origin) {
        return castles.find(origin).orElse(Owner.NEUTRAL);
    }

    void checkOwner(StackSite site, Owner owner) {
        if (site.castle()) {
            if (castleOwner(site.origin()) != owner) {
                throw new IllegalArgumentException("Гарнизон должен принадлежать владельцу замка " + site.origin());
            }
        } else if (owner == Owner.NEUTRAL) {
            throw new IllegalArgumentException("Нейтральный защитник может находиться только в замке");
        }
    }

    List<Cell> castlesOf(Side side) {
        return castleSites.values(side).sorted(ROW_ORDER).toList();
    }

    List<Cell> stacksOf(Side side) {
        return stackSites.values(side).sorted(ROW_ORDER).toList();
    }

    Ownership withCastle(Cell origin, Side side) {
        SideIndex<Cell, Cell> updated = castleSites;
        if (castleOwner(origin) instanceof Side previous) {
            updated = updated.remove(previous, origin);
        }
        return new Ownership(castles.put(Set.of(origin), side), updated.put(side, origin, origin), stackSites);
    }

    Ownership withStack(Cell origin, Owner owner) {
        return owner instanceof Side side
                ? new Ownership(castles, castleSites, stackSites.put(side, origin, origin)) : this;
    }

    Ownership withoutStack(Cell origin, Owner owner) {
        return owner instanceof Side side
                ? new Ownership(castles, castleSites, stackSites.remove(side, origin)) : this;
    }

    void validate(WorldMap map) {
        castles.entries().forEach(entry -> {
            Cell origin = entry.getKey();
            if (!WorldSnapshot.objectId(map, origin, MapObject.Type.CASTLE).equals(origin)) {
                throw new IllegalArgumentException("Неверный ключ замка " + origin);
            }
        });
    }
}
