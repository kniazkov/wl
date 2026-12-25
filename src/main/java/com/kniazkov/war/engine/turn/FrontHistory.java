package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.view.Siege;
import com.kniazkov.war.engine.state.Deployment;
import com.kniazkov.war.engine.state.WorldState;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Наблюдения каждой стороны за гарнизонами. Выбывшие стороны и взятые замки исключаются.
 * @param bySide замки с продолжающимся противостоянием в порядке независимых наблюдений
 */
public record FrontHistory(Map<Side, Map<Cell, Siege>> bySide) {
    /** Начало партии или загрузка позиции без истории. */
    public static final FrontHistory EMPTY = new FrontHistory(Map.of());
    private static final int RANGE = 8;
    private static final int ABSENCE = 3;

    /** Отделяет снимок от изменяемых таблиц. */
    public FrontHistory {
        var copy = new EnumMap<Side, Map<Cell, Siege>>(Side.class);
        bySide.forEach((side, sites) -> {
            if (sites.isEmpty()) {
                throw new IllegalArgumentException("Пустая запись противостояний");
            }
            copy.put(side, Map.copyOf(sites));
        });
        bySide = Map.copyOf(copy);
    }

    /**
     * {@return история только указанной стороны}
     * @param side наблюдатель
     */
    public Map<Cell, Siege> of(Side side) {
        return bySide.getOrDefault(side, Map.of());
    }

    FrontHistory next(GameSnapshot before, WorldState world, TurnState next) {
        if (next.phase().terminal()) {
            return EMPTY;
        }
        var previous = before.world().deployment();
        var current = world.snapshot().deployment();
        var kept = previous == current ? this : retain(previous, current);
        if (starts(before.turn(), next)) {
            return kept.observe(world, next.side().orElseThrow(), next.round());
        }
        return kept;
    }

    private boolean starts(TurnState before, TurnState next) {
        if (next.phase() != TurnPhase.ORDERS) {
            return false;
        }
        return switch (before.phase()) {
            case ORDERS -> !before.side().equals(next.side());
            case ASSESSMENT, RECRUITMENT, RECRUITMENT_DECISION, RECRUITMENT_ARRIVALS -> true;
            default -> false;
        };
    }

    private FrontHistory retain(Deployment before, Deployment after) {
        var result = this;
        for (var entry : bySide.entrySet()) {
            var side = entry.getKey();
            if (!after.castleOwners().contains(side)) {
                result = result.replace(side, Map.of());
                continue;
            }
            var sites = entry.getValue();
            var lost = sites.keySet().stream()
                    .filter(cell -> before.castle(cell).owner() != after.castle(cell).owner()).toList();
            if (!lost.isEmpty()) {
                var kept = new HashMap<>(sites);
                lost.forEach(kept::remove);
                result = result.replace(side, kept);
            }
        }
        return result;
    }

    private FrontHistory observe(WorldState world, Side side, int round) {
        var sites = new HashMap<>(of(side));
        var units = world.snapshot().deployment();
        Set<Cell> orders = new HashSet<>();
        world.snapshot().orders().queue(side).forEach(order -> orders.add(order.destination()));
        for (var castle : world.map().objects(MapObject.Type.CASTLE)) {
            var site = castle.origin();
            if (units.castle(site).owner() == side || units.at(site).isEmpty()) {
                sites.remove(site);
            } else if (orders.contains(site) || nearby(units, side, site)) {
                var known = sites.getOrDefault(site, new Siege(round, round, 0));
                sites.put(site, new Siege(known.began(), round, known.repulses()));
            }
        }
        sites.values().removeIf(contact -> round - contact.seen() >= ABSENCE);
        return replace(side, sites);
    }

    private boolean nearby(Deployment units, Side side, Cell site) {
        for (var cell : units.stacksOf(side)) {
            if (close(cell.x(), site.x()) && close(cell.y(), site.y())) {
                return true;
            }
        }
        return false;
    }

    private boolean close(int unit, int castle) {
        return unit >= castle - RANGE && unit <= castle + 1 + RANGE;
    }

    FrontHistory fought(MoveEvent.Fight fight, int round) {
        var sites = new HashMap<>(of(fight.side()));
        var known = sites.getOrDefault(fight.target(), new Siege(round, round, 0));
        boolean stopped = fight.duels().stream().allMatch(MoveEvent.Defeat::attacker);
        int failed = stopped ? (int) Math.min(Integer.MAX_VALUE, known.repulses() + 1L) : 0;
        sites.put(fight.target(), new Siege(known.began(), round, failed));
        return replace(fight.side(), sites);
    }

    private FrontHistory replace(Side side, Map<Cell, Siege> sites) {
        if (of(side).equals(sites)) {
            return this;
        }
        var next = new EnumMap<Side, Map<Cell, Siege>>(Side.class);
        next.putAll(bySide);
        if (sites.isEmpty()) {
            next.remove(side);
        } else {
            next.put(side, sites);
        }
        return new FrontHistory(next);
    }

    void validate(Deployment units, TurnState turn) {
        if (!units.castleOwners().containsAll(bySide.keySet()) || turn.phase().terminal() && !bySide.isEmpty()) {
            throw new IllegalArgumentException("Осада от имени выбывшей стороны или после окончания партии");
        }
        bySide.forEach((side, sites) -> sites.forEach((site, contact) -> {
            if (units.castle(site).owner() == side || contact.seen() > turn.round()) {
                throw new IllegalArgumentException("Осада своего замка или наблюдение из будущего");
            }
        }));
    }
}
