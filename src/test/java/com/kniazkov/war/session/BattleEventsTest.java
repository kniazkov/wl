package com.kniazkov.war.session;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.MoveEvent.Defeat;
import com.kniazkov.war.core.event.MoveEvent.Fight;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.command.CommandExecutor;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.FIELD;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Состав строя и порядок потерь берутся из реальных переходов движка. */
final class BattleEventsTest {
    private static final Cell TARGET = new Cell(11, 10);

    @Test
    void identicalDefendersAndSurvivingKnightLeaveTheirOwnPlacesOnlyOnce() {
        var saved = Orders.world().troops().add(TYPES.knight(), Side.BLUE, TARGET);
        var world = saved.state().withBonuses(saved.id(), List.of(Bonus.INVULNERABILITY));
        for (int i = 0; i < 2; i++) {
            world = world.troops().add(TYPES.spearman(), Side.BLUE, TARGET).state();
        }
        var hero = world.troops().add(TYPES.knight(), Side.RED, FIELD);
        var attack = hero.state().withBonuses(hero.id(), List.of(Bonus.COMMAND_4, Bonus.COMMAND_4));
        var after = play(attack, hero.id());
        var fight = assertInstanceOf(Fight.class, after.events().getFirst());
        assertEquals(Side.BLUE, fight.defender());
        assertEquals(List.of(TYPES.spearman(), TYPES.spearman(), TYPES.knight()), fight.defenders());
        assertEquals(List.of(new Defeat(false, 0, List.of()), new Defeat(false, 1, List.of()),
                new Defeat(false, 2, List.of())), fight.duels());
        assertTrue(after.game().world().unit(saved.id()).orElseThrow().bonuses().isEmpty());
        assertTrue(new SessionPosition(GameState.restore(attack.map(), after.game().snapshot())).events().isEmpty());
    }

    @Test
    void lossOfFlightDoesNotInventExtraDuels() {
        var world = new WorldState(Orders.map().terrain(TARGET, Terrain.WATER).build(), Orders.castles());
        var fleet = world.troops().add(TYPES.ship(), Side.BLUE, TARGET);
        var captain = fleet.state().troops().add(TYPES.knight(), Side.BLUE, TARGET);
        world = captain.state().withBonuses(captain.id(), List.of(Bonus.COMMAND_4, Bonus.COMMAND_4));
        var wing = world.troops().add(TYPES.knight(), Side.RED, FIELD);
        var first = wing.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var second = first.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var cargo = List.of(Bonus.MOVEMENT, Bonus.PRODUCTION);
        var attack = second.state().withBonuses(wing.id(), List.of(Bonus.FLIGHT))
                .withBonuses(first.id(), cargo).withBonuses(second.id(), cargo);
        var after = play(attack, wing.id(), first.id(), second.id());
        var fight = assertInstanceOf(Fight.class, after.events().getFirst());
        assertEquals(List.of(new Defeat(true, 0, List.of(1, 2))), fight.duels());
        assertTrue(after.game().world().troops().stackAt(FIELD).isEmpty());
    }

    @Test
    void ruinsShowOnlyOneKnightAndTheGuard() {
        var world = Orders.map().place(new MapObject(MapObject.Type.RUINS, TARGET)).build();
        var spec = new RuinsSpec(TYPES.wizard(), new GoldReward(1200));
        var hero = new WorldState(world, Orders.castles(), Map.of(TARGET, spec))
                .troops().add(TYPES.knight(), Side.RED, FIELD);
        var foot = hero.state().troops().add(TYPES.spearman(), Side.RED, FIELD);
        var after = play(foot.state(), hero.id(), foot.id());
        assertEquals(List.of(new Fight(Side.RED, TARGET, Owner.NEUTRAL, List.of(TYPES.knight()),
                List.of(TYPES.wizard()), List.of(new Defeat(false, 0, List.of())))), after.events());
        assertTrue(after.game().snapshot().messages().reward().isPresent());
    }

    private SessionPosition play(WorldState world, UnitId... attackers) {
        var session = new SessionPosition(Orders.start(world));
        var result = CommandExecutor.INSTANCE.execute(session.game(), Side.RED, Orders.to(TARGET, attackers));
        assertEquals(CommandResult.Applied.INSTANCE, result.result());
        return session.next(result.state(), result.events());
    }
}
