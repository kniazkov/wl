package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.view.StackMarker;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Состояния замков и обратные индексы мест на карте. Каждый замок имеет один ключ.
 * Уход последнего защитника меняет только индекс стеков.
 *
 * @param castles состояния всех замков, включая нейтральные
 * @param castleSites замки каждой стороны, включая пустые
 * @param stackSites клетки полевых стеков и гарнизонов каждой стороны
 * @param captureOrder замки каждой стороны в порядке захвата
 */
record Ownership(PagedIndex<Cell, CastleState> castles, SideIndex<Cell, Cell> castleSites,
                 SideIndex<Cell, Cell> stackSites, CastleOrder captureOrder) {
    static final Ownership EMPTY = new Ownership(PagedIndex.byCell(), new SideIndex<>(PagedIndex.byCell()),
            new SideIndex<>(PagedIndex.byCell()), CastleOrder.EMPTY);

    static Ownership initial(Map<Cell, CastleState> initial) {
        Ownership result = EMPTY;
        // Для нескольких начальных замков одной стороны порядок обхода Map не должен влиять на старт.
        var entries = initial.entrySet().stream().sorted(Map.Entry.comparingByKey(Cell.ROW_ORDER)).toList();
        for (var entry : entries) {
            CastleState state = entry.getValue();
            if (!state.validAtStart()) {
                throw new IllegalArgumentException("Неверное начальное состояние замка " + entry.getKey());
            }
            result = result.withCastle(entry.getKey(), state);
        }
        return result;
    }

    CastleState castle(Cell origin) {
        return castles.find(origin).orElseThrow(() -> new IllegalArgumentException("Не задан замок " + origin));
    }

    void checkOwner(StackSite site, Owner owner) {
        if (site.castle()) {
            if (castle(site.origin()).owner() != owner) {
                throw new IllegalArgumentException("Гарнизон должен принадлежать владельцу замка " + site.origin());
            }
        } else if (owner == Owner.NEUTRAL) {
            throw new IllegalArgumentException("Нейтральный защитник может находиться только в замке");
        }
    }

    List<Cell> castlesOf(Side side) {
        return castleSites.values(side).sorted(Cell.ROW_ORDER).toList();
    }

    Set<Side> castleOwners() {
        return castleSites.groups().keySet();
    }

    List<Cell> stacksOf(Side side) {
        return stackSites.values(side).sorted(Cell.ROW_ORDER).toList();
    }

    StackMarker marker(Cell origin, UnitStack stack) {
        return new StackMarker(origin, stack.owner(), stack.members().size(), castles.find(origin).isPresent());
    }

    List<Cell> enemyStackCells(Side observer) {
        return stackSites.groups().keySet().stream()
                .filter(side -> side != observer)
                .flatMap(stackSites::values)
                .filter(cell -> castles.find(cell).isEmpty())
                .sorted(Cell.ROW_ORDER)
                .toList();
    }

    Ownership withCastle(Cell origin, CastleState state) {
        SideIndex<Cell, Cell> updated = castleSites;
        Owner previous = castles.find(origin).map(CastleState::owner).orElse(Owner.NEUTRAL);
        if (previous != state.owner()) {
            if (previous instanceof Side oldSide) {
                updated = updated.remove(oldSide, origin);
            }
            if (state.owner() instanceof Side newSide) {
                updated = updated.put(newSide, origin, origin);
            }
        }
        CastleOrder order = captureOrder.transfer(origin, previous, state.owner());
        return new Ownership(castles.put(Set.of(origin), state), updated, stackSites, order);
    }

    Ownership withStack(Cell origin, Owner owner) {
        return owner instanceof Side side
                ? new Ownership(castles, castleSites, stackSites.put(side, origin, origin), captureOrder) : this;
    }

    Ownership withoutStack(Cell origin, Owner owner) {
        return owner instanceof Side side
                ? new Ownership(castles, castleSites, stackSites.remove(side, origin), captureOrder) : this;
    }

    Ownership withoutStacks(Side side) {
        return new Ownership(castles, castleSites, stackSites.without(side), captureOrder);
    }

    void validate(WorldMap map, WorldSnapshot snapshot) {
        captureOrder.validate(castles);
        for (MapObject object : map.objects(MapObject.Type.CASTLE)) {
            CastleState state = castle(object.origin());
            state.knownTo().forEach(side -> Accounts.require(snapshot, side));
            var products = state.spec().products();
            products.forEach(snapshot::validateType);
            if (products.contains(snapshot.rules().units().ship()) && map.shipExits(object.origin()).isEmpty()) {
                throw new IllegalArgumentException("Не определён выход верфи к воде " + object.origin());
            }
        }
        castles.entries().forEach(entry -> {
            Cell origin = entry.getKey();
            if (!WorldSnapshot.objectId(map, origin, MapObject.Type.CASTLE).equals(origin)) {
                throw new IllegalArgumentException("Неверный ключ замка " + origin);
            }
        });
    }
}
