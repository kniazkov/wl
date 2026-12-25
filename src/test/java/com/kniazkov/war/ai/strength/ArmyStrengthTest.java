package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P08.1 и таблицы наступательной силы: одна сумма на одно направление, один вклад на бойца. */
final class ArmyStrengthTest {
    private static final Cell FIELD = new Cell(10, 10);
    private static final Cell CYAN = new Cell(15, 10);
    private static final Cell YELLOW = new Cell(40, 10);
    private static final Set<Side> SIDES = Set.of(Side.ORANGE, Side.CYAN, Side.YELLOW, Side.GREEN);

    @Test
    void p081OneHundredStrengthAtZeroAndSixRoundsGivesOneHundredAndTwentyFive() {
        var soldier = fighter(1, 100, timing(CYAN, Side.CYAN, 0), timing(YELLOW, Side.YELLOW, 6));
        var army = evaluate(soldier).sides().get(Side.ORANGE);
        assertEquals(100.0, army.overall().offensive());
        assertEquals(100.0, army.against().get(Side.CYAN).offensive());
        assertEquals(25.0, army.against().get(Side.YELLOW).offensive());
        assertEquals(6, army.against().get(Side.YELLOW).meanTime().orElseThrow());
        assertEquals(0.25, army.against().get(Side.YELLOW).share());
        var contribution = army.against().get(Side.YELLOW).contributions().get(soldier.fighter());
        assertEquals(100.0, contribution.fighter().strength());
        assertEquals(6, contribution.time().orElseThrow());
        assertEquals(YELLOW, contribution.nearest().orElseThrow().castle());
        assertEquals(25.0, contribution.value());
    }

    @Test
    void everyHalfLifeAndEveryArmyDistributionFromTheDesignTable() {
        var table = Map.of(0, 100.0, 1, 79.3700525984, 2, 62.9960524947, 3, 50.0, 6, 25.0, 9, 12.5);
        table.forEach((round, value) -> {
            var measure = evaluate(fighter(1, 100, timing(YELLOW, Side.YELLOW, round)))
                    .sides().get(Side.ORANGE).overall();
            assertEquals(value, measure.offensive(), 1e-8);
        });
        var eighty = evaluate(fighter(1, 80, timing(CYAN, Side.CYAN, 0)),
                fighter(2, 20, timing(YELLOW, Side.YELLOW, 6))).sides().get(Side.ORANGE).overall();
        assertEquals(85.0, eighty.offensive());
        assertEquals(1.2, eighty.meanTime().orElseThrow());
        var fifty = evaluate(fighter(1, 50, timing(CYAN, Side.CYAN, 0)),
                fighter(2, 50, timing(YELLOW, Side.YELLOW, 6))).sides().get(Side.ORANGE).overall();
        assertEquals(62.5, fifty.offensive());
        assertEquals(3, fifty.meanTime().orElseThrow());
        var allThree = evaluate(fighter(1, 100, timing(CYAN, Side.CYAN, 3))).sides().get(Side.ORANGE).overall();
        assertEquals(50.0, allThree.offensive());
        assertEquals(3, allThree.meanTime().orElseThrow());
    }

    @Test
    void oneArmyCanBeStrongAgainstOneOpponentAndAnotherWeakAgainstBoth() {
        var orange = fighter(1, 100, timing(CYAN, Side.CYAN, 0), timing(YELLOW, Side.YELLOW, 6));
        var green = new FighterTiming(Side.GREEN, new FighterRef.Own(new UnitId(2)), FIELD, 100,
                List.of(timing(CYAN, Side.CYAN, 6), timing(YELLOW, Side.YELLOW, 6)));
        var result = evaluate(orange, green);
        assertEquals(100.0, result.sides().get(Side.ORANGE).overall().offensive());
        assertEquals(25.0, result.sides().get(Side.GREEN).overall().offensive());
        assertEquals(25.0, result.sides().get(Side.ORANGE).against().get(Side.YELLOW).offensive());
        assertEquals(25.0, result.sides().get(Side.GREEN).against().get(Side.YELLOW).offensive());
        var slowerDecay = ArmyStrengthPass.INSTANCE.analyze(new ArmyStrengthInput(SIDES, List.of(orange), 6));
        assertEquals(50.0, slowerDecay.sides().get(Side.ORANGE).against().get(Side.YELLOW).offensive());
    }

    @Test
    void duplicatePathsTargetsAndFighterRowsDoNotMultiplyAnyContribution() {
        var a = fighter(1, 40, timing(CYAN, Side.CYAN, 3), timing(CYAN, Side.CYAN, 0));
        var b = fighter(1, 40, timing(YELLOW, Side.YELLOW, 6), timing(new Cell(16, 10), Side.CYAN, 0),
                new TargetTiming(CYAN, Side.CYAN, OptionalInt.empty()));
        var other = fighter(2, 60, timing(CYAN, Side.CYAN, 0));
        var report = evaluate(a, b, other);
        var army = report.sides().get(Side.ORANGE);
        assertEquals(100.0, army.overall().total());
        assertEquals(100.0, army.overall().offensive());
        assertEquals(2, army.overall().contributions().size());
        assertEquals(10.0, army.against().get(Side.YELLOW).offensive());
        assertEquals(60.0, army.against().get(Side.YELLOW).unreachable());
        assertEquals(report, evaluate(other, b, a));
        assertThrows(IllegalArgumentException.class, () -> evaluate(a, fighter(1, 41)));
    }

    @Test
    void unreachableFightersDoNotChangeOffenseAndEmptyArmyHasNoMean() {
        var reachable = fighter(1, 100, timing(CYAN, Side.CYAN, 3));
        var isolated = fighter(2, 20, new TargetTiming(CYAN, Side.CYAN, OptionalInt.empty()));
        var army = evaluate(reachable, isolated).sides().get(Side.ORANGE).overall();
        assertEquals(120.0, army.total());
        assertEquals(50.0, army.offensive());
        assertEquals(20.0, army.unreachable());
        assertEquals(3, army.meanTime().orElseThrow());
        var noRoute = evaluate(isolated).sides().get(Side.ORANGE).overall();
        assertTrue(noRoute.meanTime().isEmpty());
        assertEquals(20.0, noRoute.unreachable());
        var empty = evaluate(reachable).sides().get(Side.GREEN).overall();
        assertEquals(0.0, empty.total());
        assertEquals(0.0, empty.share());
        assertTrue(empty.meanTime().isEmpty());
        assertTrue(empty.contributions().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> army.contributions().clear());
    }

    private static ArmyStrengthReport evaluate(FighterTiming... fighters) {
        return ArmyStrengthPass.INSTANCE.analyze(new ArmyStrengthInput(SIDES, List.of(fighters), 3));
    }

    private static FighterTiming fighter(long id, double strength, TargetTiming... targets) {
        return new FighterTiming(Side.ORANGE, new FighterRef.Own(new UnitId(id)), FIELD, strength, List.of(targets));
    }

    private static TargetTiming timing(Cell castle, Side owner, int round) {
        return new TargetTiming(castle, owner, OptionalInt.of(round));
    }
}
