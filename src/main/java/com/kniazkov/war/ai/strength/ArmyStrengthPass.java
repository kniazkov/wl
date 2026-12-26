package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Function;

/** P08: вычисляет наступательную силу по готовым срокам P07 без повторного счёта бойцов. */
public enum ArmyStrengthPass implements Pass<ArmyStrengthInput, ArmyStrengthReport> {
    /** Чистое суммирование, не зависит от порядка передачи входных результатов. */
    INSTANCE;

    @Override
    public ArmyStrengthReport analyze(ArmyStrengthInput input) {
        var fighters = unique(input);
        Map<Side, SideStrength> report = new EnumMap<>(Side.class);
        for (var side : Side.values()) {
            if (input.sides().contains(side)) {
                var army = fighters.getOrDefault(side, Map.of()).values().stream()
                        .sorted((a, b) -> FighterRef.ORDER.compare(a.fighter(), b.fighter())).toList();
                report.put(side, evaluate(side, army, input.sides(), input.halfLife()));
            }
        }
        return new ArmyStrengthReport(report, input.halfLife());
    }

    /**
     * Оценивает только действующий цвет уже подготовленной ограниченной перспективы.
     * Не перестраивает её бойцов и никогда не требует частных сведений о замках или казне.
     * @param view подготовленная перспектива с модельными собственными бойцами
     * @param references соответствие локальных номеров исходным стабильным ссылкам
     * @return P08 действующего цвета по всем видимым городам соперников
     */
    public SideStrength fromPerspective(Inspection view, Function<UnitId, FighterRef> references) {
        var input = new ArmyTimings(view).projected(references);
        var army = unique(input).getOrDefault(view.observer(), Map.of()).values().stream()
                .sorted((a, b) -> FighterRef.ORDER.compare(a.fighter(), b.fighter())).toList();
        return evaluate(view.observer(), army, input.sides(), input.halfLife());
    }

    private static Map<Side, Map<FighterRef, FighterTiming>> unique(ArmyStrengthInput input) {
        Map<Side, Map<FighterRef, FighterTiming>> sides = new EnumMap<>(Side.class);
        for (var fighter : input.fighters()) {
            sides.computeIfAbsent(fighter.owner(), ignored -> new HashMap<>())
                    .merge(fighter.fighter(), fighter, ArmyStrengthPass::merge);
        }
        return sides;
    }

    private static FighterTiming merge(FighterTiming a, FighterTiming b) {
        if (Double.compare(a.strength(), b.strength()) != 0 || !a.origin().equals(b.origin())) {
            throw new IllegalArgumentException("Несогласованные сведения об одном бойце");
        }
        var targets = new ArrayList<>(a.targets());
        targets.addAll(b.targets());
        return new FighterTiming(a.owner(), a.fighter(), a.origin(), a.strength(), targets);
    }

    private static SideStrength evaluate(Side side, List<FighterTiming> army, Set<Side> sides, double halfLife) {
        Map<Side, ArmyMeasure> directions = new EnumMap<>(Side.class);
        for (var opponent : Side.values()) {
            if (opponent != side && sides.contains(opponent)) {
                directions.put(opponent, measure(army, Optional.of(opponent), halfLife));
            }
        }
        return new SideStrength(measure(army, Optional.empty(), halfLife), directions);
    }

    private static ArmyMeasure measure(List<FighterTiming> army, Optional<Side> opponent, double halfLife) {
        var contributions = new LinkedHashMap<FighterRef, FighterContribution>();
        double total = 0;
        double offensive = 0;
        double unreachable = 0;
        double reachable = 0;
        double time = 0;
        for (var fighter : army) {
            var contribution = contribution(fighter, opponent, halfLife);
            contributions.put(fighter.fighter(), contribution);
            total += fighter.strength();
            offensive += contribution.value();
            if (contribution.time().isPresent()) {
                reachable += fighter.strength();
                time += fighter.strength() * contribution.time().orElseThrow();
            } else {
                unreachable += fighter.strength();
            }
        }
        var mean = reachable == 0 ? OptionalDouble.empty() : OptionalDouble.of(time / reachable);
        return new ArmyMeasure(total, offensive, mean, unreachable, contributions);
    }

    private static FighterContribution contribution(FighterTiming fighter, Optional<Side> opponent, double halfLife) {
        var relevant = opponent.map(side -> new FighterTiming(fighter.owner(), fighter.fighter(), fighter.origin(),
                fighter.strength(), fighter.targets().stream().filter(target -> target.owner() == side).toList()))
                .orElse(fighter);
        var nearest = relevant.targets().stream().filter(target -> target.round().isPresent()).min(TargetTiming.ORDER);
        double value = nearest.map(target -> relevant.strength()
                * StrictMath.pow(2.0, -target.round().orElseThrow() / halfLife)).orElse(0.0);
        return new FighterContribution(relevant, nearest, value);
    }
}
