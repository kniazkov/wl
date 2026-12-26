package com.kniazkov.war.ai.projection;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.rules.sites.SiteArrival;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** Автоматические эффекты условных посещений; не наблюдение за историей живой партии. */
final class PresumedArrival {
    private PresumedArrival() {
    }

    static PresumedPosition apply(PresumedPosition before, List<PlacedFighter> placements, List<Cell> path) {
        validate(before, placements, path);
        var readers = EnumSet.noneOf(Side.class);
        var units = placements.stream().map(PlacedFighter::unit).toList();
        for (var cell : path) {
            var effect = SiteArrival.at(before.map(), cell);
            units = units.stream().map(effect::bless).toList();
            // Вся группа уже находится в посещённой клетке; ранее стоявший там
            // рыцарь принадлежит тому же цвету. Исторический доступ не читаем.
            var arrived = new ArrayList<>(units);
            before.roster().stack(before.site(cell)).forEach(fighter -> arrived.add(fighter.model()));
            effect.reader(arrived).ifPresent(readers::add);
        }
        var destination = before.site(path.getLast());
        var next = units.stream().map(unit -> new PlacedFighter(unit, destination)).toList();
        return before.advance(ProjectionDelta.movement(next)).withReaders(readers);
    }

    private static void validate(PresumedPosition position, List<PlacedFighter> placements, List<Cell> path) {
        if (placements.isEmpty() || path.isEmpty() || path.stream()
                .anyMatch(cell -> !position.map().contains(cell) || position.board().hostile(cell, position.actor())
                        || position.board().guarded(cell))) {
            throw new IllegalArgumentException("Нужен проверенный небоевой путь");
        }
        var destination = position.site(path.getLast());
        var origin = position.roster().fighter(placements.getFirst().unit().id()).orElseThrow().cell();
        if (placements.stream().anyMatch(item -> !item.cell().equals(destination)
                || item.unit().owner() != position.actor()
                || position.roster().fighter(item.unit().id()).filter(fighter -> fighter.cell().equals(origin))
                .isEmpty()) || !adjacent(position, origin, path)) {
            throw new IllegalArgumentException("Несогласованное прибытие");
        }
    }

    private static boolean adjacent(PresumedPosition position, Cell origin, List<Cell> path) {
        var current = origin;
        for (var raw : path) {
            var next = position.site(raw);
            if (!position.board().adjacent(current, next)) {
                return false;
            }
            current = next;
        }
        return true;
    }

    static PresumedPosition afterBattle(PresumedPosition before, PresumedPosition after, List<PlacedFighter> placed) {
        var readers = EnumSet.noneOf(Side.class);
        for (var item : placed) {
            var unit = item.unit();
            if (before.roster().fighter(unit.id()).filter(fighter -> !fighter.cell().equals(item.cell())).isPresent()) {
                var effect = SiteArrival.at(after.map(), item.cell());
                effect.reader(after.roster().stack(item.cell()).stream().map(PresumedFighter::model).toList())
                        .ifPresent(readers::add);
            }
        }
        // P10 уже выполнил благословение победителей и отступивших общим правилом.
        return after.withReaders(readers);
    }
}
