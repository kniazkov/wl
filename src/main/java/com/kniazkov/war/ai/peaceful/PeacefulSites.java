package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.defense.ThreatResult;
import com.kniazkov.war.ai.defense.TurnMoment;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Кандидаты мест по открытой географии и переданным фактам угроз, без поиска маршрута. */
final class PeacefulSites {
    final PresumedPosition position;
    final Set<Cell> castles;
    final Set<Cell> friendly;
    final Set<Cell> mandatory;
    final Set<Cell> defense;
    final Set<Cell> hostile;
    final Map<Cell, PeacefulTarget.Threat> threats;
    final Map<Cell, Set<Cell>> advances;

    PeacefulSites(PeacefulCatalogQuery query) {
        position = query.position();
        castles = position.castles().keySet().stream()
                .filter(cell -> position.ownerAt(cell).orElseThrow() == position.actor())
                .collect(Collectors.toUnmodifiableSet());
        mandatory = castles.size() == 1 ? castles : Set.of();
        friendly = position.roster().stacks().keySet().stream()
                .filter(cell -> position.ownerAt(cell).orElseThrow() == position.actor())
                .collect(Collectors.toUnmodifiableSet());
        var enemies = new HashSet<>(position.castles().keySet());
        enemies.addAll(position.roster().stacks().keySet());
        enemies.removeIf(cell -> !position.board().hostile(cell, position.actor()));
        hostile = Set.copyOf(enemies);
        threats = threats(query);
        defense = defense();
        advances = advances(query);
    }

    private Map<Cell, PeacefulTarget.Threat> threats(PeacefulCatalogQuery query) {
        var result = new HashMap<Cell, PeacefulTarget.Threat>();
        var next = new TurnMoment(position.round() + 1, position.actor());
        for (var threat : query.threats()) {
            var target = threat.candidate().target();
            if (!position.map().contains(target) || position.ownerAt(target).orElse(null) != position.actor()
                    || threat.candidate().attacker() == position.actor() || threat.start().compareTo(next) >= 0) {
                continue;
            }
            var level = level(threat, next);
            result.merge(position.site(target), level, (a, b) -> a.compareTo(b) > 0 ? a : b);
        }
        return Map.copyOf(result);
    }

    private static PeacefulTarget.Threat level(ThreatResult threat, TurnMoment next) {
        return switch (threat.status()) {
            case POSSIBLE -> threat.deadline().orElseThrow().compareTo(next) < 0
                    ? PeacefulTarget.Threat.POSSIBLE : PeacefulTarget.Threat.NONE;
            case OMITTED, UNKNOWN -> PeacefulTarget.Threat.UNKNOWN;
            case IMPOSSIBLE -> PeacefulTarget.Threat.NONE;
        };
    }

    private Map<Cell, Set<Cell>> advances(PeacefulCatalogQuery query) {
        var result = new HashMap<Cell, Set<Cell>>();
        for (var threat : query.threats()) {
            if (threat.candidate().attacker() == position.actor() && threat.plan().isPresent()) {
                var origin = threat.candidate().origin();
                threat.plan().orElseThrow().steps().stream()
                        .filter(step -> step.round() == 0 && step.action() != Action.ATTACK
                                && available(step.to()))
                        .forEach(step -> result.computeIfAbsent(origin, ignored -> new HashSet<>()).add(step.to()));
            }
        }
        return Map.copyOf(result);
    }

    private Set<Cell> defense() {
        var result = new HashSet<Cell>();
        var map = position.map();
        for (int y = 0; y < map.size(); y++) {
            for (int x = 0; x < map.size(); x++) {
                var cell = new Cell(x, y);
                if (available(cell) && (map.hasBridge(cell) || narrow(position, cell))) {
                    result.add(cell);
                }
            }
        }
        return Set.copyOf(result);
    }

    static boolean narrow(PresumedPosition position, Cell cell) {
        var map = position.map();
        // Это лишь кандидат для будущей проверки прикрытия и обхода P49.
        return map.hasGround(cell) && Arrays.stream(Direction.values()).map(cell::step)
                .filter(map::contains).filter(map::hasGround).count() <= 3;
    }

    boolean available(Cell cell) {
        return !position.board().hostile(cell, position.actor()) && !position.board().guarded(cell)
                && position.board().fits(cell, 1) && position.map().objectAt(cell)
                .filter(object -> object.type() != MapObject.Type.CASTLE).isEmpty();
    }

    PeacefulTarget.Threat threat(Cell target) {
        return threats.getOrDefault(target, PeacefulTarget.Threat.NONE);
    }
}
