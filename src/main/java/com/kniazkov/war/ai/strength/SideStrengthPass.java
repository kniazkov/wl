package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.pass.Pass;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.strength.RoundStrength;
import com.kniazkov.war.core.view.strength.SideScore;
import java.util.EnumMap;
import java.util.List;

/** P12: складывает ценность армии, владений и дополнительных возможностей рыцарей. */
public enum SideStrengthPass implements Pass<PositionGraph, RoundStrength> {
    /** Чистая оценка актуальной позиции. */
    INSTANCE;

    @Override
    public RoundStrength analyze(PositionGraph graph) {
        return evaluate(graph, ArmyPositionPass.INSTANCE.analyze(graph));
    }

    /**
     * Использует уже рассчитанный P08 для этого же графа, не повторяя поиск маршрутов.
     * @param graph актуальные сведения наблюдателя
     * @param army оценка P08 этой позиции
     * @return оценки действующих сторон
     */
    public RoundStrength evaluate(PositionGraph graph, ArmyStrengthReport army) {
        var view = graph.facts();
        var scores = new EnumMap<Side, SideScore>(Side.class);
        for (var cell : view.map().objects(MapObject.Type.CASTLE).stream().map(MapObject::origin)
                .sorted(Cell.ROW_ORDER).toList()) {
            if (view.ownerAt(cell).orElseThrow() instanceof Side side) {
                var score = scores.computeIfAbsent(side, key -> fighters(view, army.sides().get(key)));
                scores.put(side, new SideScore(score.army(), score.castles() + castle(view, cell, side),
                        score.knights()));
            }
        }
        return new RoundStrength(graph.round(), scores);
    }

    private static SideScore fighters(Inspection view, SideStrength army) {
        var measure = army.overall();
        double knights = measure.contributions().keySet().stream().sorted(FighterRef.ORDER)
                .mapToInt(ref -> knight(view, ref)).sum();
        return new SideScore(measure.offensive(), 0, knights);
    }

    private static int knight(Inspection view, FighterRef ref) {
        if (ref instanceof FighterRef.Own own) {
            var unit = view.ownUnit(own.id()).orElseThrow().unit();
            return unit.type().canCarryBonuses() ? 2 + unit.bonusValue() : 0;
        }
        // Чужая иконка не раскрывает ни содержимое мешка, ни собственные бонусы рыцаря.
        return ((FighterRef.Visible) ref).type().canCarryBonuses() ? 2 : 0;
    }

    private static double castle(Inspection view, Cell cell, Side side) {
        if (side == view.observer()) {
            var own = view.ownCastle(cell).orElseThrow();
            return value(own.tax(), own.fortification(), own.products());
        }
        var other = view.castle(cell).orElseThrow();
        return value(other.estimatedTax(), other.fortification(), other.products());
    }

    private static double value(int tax, int walls, List<UnitType> products) {
        var production = products.stream().filter(type -> type.productionTime().isPresent())
                .mapToDouble(type -> (double) type.strength() / type.productionTime().orElseThrow())
                .max().orElse(0);
        // Казна не входит в S: последствия выплаты и выпуска уже моделирует P11.
        return 6 + tax / 35.0 + walls / 2.0 + production;
    }
}
