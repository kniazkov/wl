package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Конкуренция покупок разных замков за общие деньги. */
final class ConstructionTest {
    private static final Cell NORTH = new Cell(8, 8);
    private static final Cell EAST = new Cell(17, 8);
    private static final Cell SOUTH = new Cell(8, 17);

    @Test
    void twoCheapImprovementsCanOutweighTheBestSinglePurchase() {
        var selection = new Construction(campaign(100));
        selection.consider(NORTH, List.of(new Construction.Offer(100, 100, 6)));
        selection.consider(EAST, List.of(new Construction.Offer(60, 60, 4)));
        selection.consider(SOUTH, List.of(new Construction.Offer(40, 40, 4)));
        assertEquals(EAST, selection.first().orElseThrow());
    }

    @Test
    void cannotBuyTwoMutuallyExclusivePlansForOneCastle() {
        var selection = new Construction(campaign(100));
        selection.consider(NORTH, List.of(new Construction.Offer(40, 40, 4),
                new Construction.Offer(40, 100, 5)));
        selection.consider(EAST, List.of(new Construction.Offer(100, 100, 7)));
        assertEquals(EAST, selection.first().orElseThrow());
    }

    @Test
    void protectsTheSecondInstallmentFromOtherPurchases() {
        var campaign = campaign(200);
        // Три замка дают 105. После заказа на 220 для второго замка останется только 85.
        assertTrue(campaign.permits(200, 300));
        assertFalse(campaign.permits(200, 320));
        var selection = new Construction(campaign);
        selection.consider(NORTH, List.of(new Construction.Offer(100, 100, 5)));
        selection.consider(EAST, List.of(new Construction.Offer(100, 220, 6)));
        assertEquals(EAST, selection.first().orElseThrow());
    }

    private Campaign campaign(int coins) {
        var map = new WorldMapBuilder(64);
        for (var site : List.of(NORTH, SOUTH, EAST)) {
            map.place(new MapObject(MapObject.Type.CASTLE, site));
        }
        var spec = new CastleSpec(35, List.of(UnitCatalog.V1.spearman()));
        var town = CastleState.starting(spec, Side.RED);
        var world = new WorldState(map.build(), Map.of(NORTH, town, SOUTH, town, EAST, town));
        var funds = world.economy().spend(Side.RED, 250 - coins);
        var treasury = new Treasury(new PositionInspection(funds, Side.RED));
        return new Campaign(Map.of(), 1, treasury);
    }
}
