package com.kniazkov.war.ai.projection;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.stack.UnitStack;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Проверяет структурные границы модели, но не объявляет условное действие фактом партии. */
final class ProjectionValidation {
    private ProjectionValidation() {
    }

    static void validate(WorldMap map, Map<Cell, PresumedCastle> castles, PresumedRoster roster, PresumedSites sites) {
        validateCastles(map, castles);
        var active = castles.values().stream().map(PresumedCastle::owner).collect(Collectors.toSet());
        roster.stacks().forEach((cell, group) -> {
            var owner = stackOwner(group, active);
            placement(map, castles.get(cell), cell, owner, group);
        });
        validateSites(map, sites);
    }

    private static void validateCastles(WorldMap map, Map<Cell, PresumedCastle> castles) {
        var cells = map.objects(MapObject.Type.CASTLE).stream().map(MapObject::origin).collect(Collectors.toSet());
        if (!castles.keySet().equals(cells)) {
            throw new IllegalArgumentException("Не все города карты представлены в модели");
        }
        castles.forEach((cell, town) -> {
            if (!cell.equals(town.cell())) {
                throw new IllegalArgumentException("Неверная координата города");
            }
        });
    }

    private static void validateSites(WorldMap map, PresumedSites sites) {
        for (var cell : sites.bags()) {
            if (!canonical(map, cell) || !map.hasGround(cell)) {
                throw new IllegalArgumentException("Недопустимое место мешка");
            }
        }
        for (var cell : sites.guarded()) {
            if (map.objectAt(cell).filter(object -> object.type() == MapObject.Type.RUINS).isEmpty()) {
                throw new IllegalArgumentException("Недопустимое место охраняемых руин");
            }
        }
    }

    private static Owner stackOwner(List<PresumedFighter> group, Set<Owner> active) {
        var owner = group.getFirst().model().owner();
        if (group.stream().anyMatch(fighter -> fighter.model().owner() != owner)) {
            throw new IllegalArgumentException("Смешаны стороны в предполагаемом стеке");
        }
        if (owner != Owner.NEUTRAL && !active.contains(owner)) {
            throw new IllegalArgumentException("Остался стек выбывшей стороны");
        }
        return owner;
    }

    private static void placement(WorldMap map, PresumedCastle town, Cell cell, Owner owner,
                                  List<PresumedFighter> group) {
        if (!canonical(map, cell)) {
            throw new IllegalArgumentException("Неканоническая клетка стека");
        }
        boolean invalid = town == null ? group.size() > UnitStack.FIELD_LIMIT || owner == Owner.NEUTRAL
                : invalidGarrison(town, owner, group);
        if (invalid) {
            throw new IllegalArgumentException("Недопустимое размещение предполагаемого стека");
        }
        // Исходный публичный стек может держаться на неизвестном бонусе полёта.
        // Не объявляем его невозможным из-за выбранного базового допущения.
    }

    private static boolean canonical(WorldMap map, Cell cell) {
        return map.contains(cell) && map.objectAt(cell).map(MapObject::origin).orElse(cell).equals(cell);
    }

    private static boolean invalidGarrison(PresumedCastle town, Owner owner, List<PresumedFighter> group) {
        return town.owner() != owner || group.size() > UnitStack.CASTLE_LIMIT
                || group.stream().anyMatch(fighter -> !fighter.model().type().canJoinGarrison());
    }
}
