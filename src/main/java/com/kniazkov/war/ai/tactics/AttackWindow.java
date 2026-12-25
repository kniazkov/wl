package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.OwnCastleView;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleLine;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Сколько покупок и выпусков успеет произойти до удара одной стороны. */
record AttackWindow(int turns, int releases, List<BattleLine> waves) {
    AttackWindow {
        waves = List.copyOf(waves);
    }

    double risk(OwnCastleView town, Garrison force, int walls) {
        var line = force.at(releases, walls);
        var battle = BattleEstimate.calculate(waves, line);
        double loss = battle.victory().doubleValue() * Objective.transfer(town, walls);
        return Math.max(0, loss + battle.damage().doubleValue() - battle.loss().doubleValue());
    }

    static List<AttackWindow> possible(Side defender, List<Threats.Strike> strikes) {
        var result = new ArrayList<AttackWindow>();
        var bySide = new EnumMap<Side, List<Threats.Strike>>(Side.class);
        for (var strike : strikes) {
            result.add(wave(defender, List.of(strike)));
            bySide.computeIfAbsent(strike.owner(), key -> new ArrayList<>()).add(strike);
        }
        for (var group : bySide.values()) {
            if (group.size() > 1) {
                series(defender, strongest(group), result);
            }
        }
        return List.copyOf(result);
    }

    private static List<Threats.Strike> strongest(List<Threats.Strike> strikes) {
        Map<Cell, Threats.Strike> origins = new LinkedHashMap<>();
        strikes.stream().sorted(Comparator.comparingInt(Threats.Strike::strength).reversed()
                .thenComparingInt(Threats.Strike::moves)).forEach(raid -> origins.putIfAbsent(raid.origin(), raid));
        return origins.values().stream().limit(3).toList();
    }

    private static void series(Side defender, List<Threats.Strike> choices, List<AttackWindow> result) {
        for (var first : choices) {
            for (var second : choices) {
                if (first == second) {
                    continue;
                }
                result.add(wave(defender, List.of(first, second)));
                for (var third : choices) {
                    if (third != first && third != second) {
                        result.add(wave(defender, List.of(first, second, third)));
                    }
                }
            }
        }
    }

    private static AttackWindow wave(Side defender, List<Threats.Strike> group) {
        int turns = group.stream().mapToInt(Threats.Strike::moves).max().orElseThrow();
        // Цвет, уже ходивший в этом раунде, атакует после следующего выпуска и до нашего хода.
        int releases = group.getFirst().owner().compareTo(defender) < 0 ? turns : turns - 1;
        return new AttackWindow(turns, releases, group.stream().map(Threats.Strike::attack).toList());
    }
}
