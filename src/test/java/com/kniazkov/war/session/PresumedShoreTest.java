package com.kniazkov.war.session;

import com.kniazkov.war.ai.approach.ApproachPass;
import com.kniazkov.war.ai.approach.ApproachQuery;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Даже стоящий у берега корабль может быть занятым ресурсом. */
final class PresumedShoreTest {
    @Test
    void adjacentShoreAttackNeedsAvailableStationaryShip() {
        var source = new Cell(27, 28);
        var map = AssaultFixtures.mountains(Orders.ENEMY).terrain(source, Terrain.WATER);
        var ship = AssaultFixtures.world(map, Orders.ENEMY).troops().add(TYPES.ship(), Side.RED, source);
        var foot = ship.state().troops().add(TYPES.spearman(), Side.RED, source);
        var game = Orders.start(foot.state());
        var position = PresumedPosition.from(new PositionGraph(new SessionPosition(game).forPlayer(Side.BLUE)),
                Side.RED);
        var fighter = position.roster().stack(source).stream().filter(item -> item.model().type().canJoinGarrison())
                .findFirst().orElseThrow().reference();
        var carrier = position.roster().stack(source).stream().filter(item -> !item.model().type().canJoinGarrison())
                .findFirst().orElseThrow().reference();
        var allowed = ApproachPass.INSTANCE.analyze(new ApproachQuery(position, source, Set.of(fighter),
                Orders.ENEMY, Set.of())).orElseThrow();
        assertEquals(Set.of(carrier), allowed.carriers());
        assertEquals(position, allowed.position());
        assertTrue(ApproachPass.INSTANCE.analyze(new ApproachQuery(position, source, Set.of(fighter),
                Orders.ENEMY, Set.of(carrier))).isEmpty());
        var captured = Orders.apply(game, Orders.to(Orders.ENEMY, foot.id()));
        assertEquals(Side.RED, captured.world().castles().at(Orders.ENEMY).owner());
        assertEquals(source, captured.world().troops().location(ship.id()).orElseThrow());
    }
}
