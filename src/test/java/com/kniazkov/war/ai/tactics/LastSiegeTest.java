package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.view.Siege;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleLine;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** При затяжной осаде последний замок всех соперников приносит победу. */
final class LastSiegeTest {
    private static final Cell HOME = new Cell(8, 8);
    private static final Cell FORT = new Cell(17, 8);
    private static final Cell OTHER = new Cell(8, 17);
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final CastleSpec SPEC = new CastleSpec(35, List.of(TYPES.spearman()));

    @Test
    void ignoresNeutralCastlesButRequiresBothSignsOfStalemate() {
        var neutral = CastleState.neutral(SPEC, 1);
        assertEquals(100, target(neutral, 4, 2).victory());
        assertEquals(0, target(neutral, 3, 2).victory());
        assertEquals(0, target(neutral, 4, 1).victory());
        assertEquals(0, target(CastleState.starting(SPEC, Side.BLUE), 4, 2).victory());
        assertEquals(0, target(CastleState.starting(SPEC, Side.YELLOW), 4, 2).victory());
    }

    @Test
    void victoryReplacesTerritoryAndLossesOnlyInTheWinningOutcomes() {
        var units = List.of(TYPES.spearman());
        var line = BattleLine.visible(units, 0);
        var goal = new Objective(FORT, Side.BLUE, units, line, 20, 100);
        var waves = List.of(line);
        var battle = BattleEstimate.calculate(waves, line);
        // Из 25 пар бросков 10 завершают партию, в остальных 15 теряем копейщика.
        assertEquals(0.4 * 100 - 0.6 * 3, goal.gain(battle, 12, waves), 1e-10);
    }

    private Objective target(CastleState other, int round, int repulses) {
        var builder = new WorldMapBuilder(64);
        for (var site : List.of(HOME, FORT, OTHER)) {
            builder.place(new MapObject(MapObject.Type.CASTLE, site));
        }
        var map = builder.build();
        var castles = Map.of(HOME, CastleState.starting(SPEC, Side.RED),
                FORT, CastleState.starting(SPEC, Side.BLUE), OTHER, other);
        var view = new PositionInspection(new WorldState(map, castles), Side.RED);
        var campaign = new Campaign(Map.of(FORT, new Siege(1, round, repulses)), round, Treasury.EMPTY);
        return new Position(new DistanceAtlas(map, 1), view, campaign).target(FORT);
    }
}
