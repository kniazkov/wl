package com.kniazkov.war.session;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.command.FieldCommand.MoveTo;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.MessageView;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Защитник, награда и мешок на одной клетке. */
final class RuinsCommandTest {
    private static final Cell RUINS = new Cell(11, 10);

    @Test
    void rewardIsSavedOnceBeforeTheBagAndHiddenFromOpponents() {
        var reward = new GoldReward(1200);
        var world = ruins(new RuinsSpec(Orders.TYPES.wizard(), reward));
        var hero = world.troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var donor = hero.state().troops().add(Orders.TYPES.knight(), Side.RED, Orders.HOME);
        var before = donor.state().withBonuses(donor.id(), List.of(Bonus.FLIGHT)).troops()
                .removeCasualty(donor.id(), RUINS).withBonuses(hero.id(), List.of(Bonus.COMMAND_1));
        var game = Orders.start(before);
        long gold = game.world().economy().of(Side.RED).gold();
        var won = Orders.apply(game, Orders.to(RUINS, hero.id()));
        assertEquals(TurnPhase.RUINS_REWARD, won.turn().phase());
        var shown = new SessionPosition(won);
        var message = new MessageView.Reward(RUINS, reward, 0);
        assertEquals(message, shown.forPlayer(Side.RED).pendingDecision().orElseThrow());
        assertTrue(shown.forPlayer(Side.BLUE).pendingDecision().isEmpty());
        Orders.reject(won, Side.RED, Go.INSTANCE, RejectionReason.WRONG_PHASE);
        var pickup = Orders.apply(won, GameCommand.CLOSE_REWARD);
        assertEquals(TurnPhase.PICKUP, pickup.turn().phase());
        var collected = Orders.apply(pickup, BonusCommand.Answer.TAKE_ALL);
        assertEquals(gold + 1200, collected.world().economy().of(Side.RED).gold());
        assertEquals(2, collected.world().unit(hero.id()).orElseThrow().bonuses().size());
        Orders.reject(collected, Side.RED, GameCommand.CLOSE_REWARD, RejectionReason.WRONG_PHASE);
    }

    @Test
    void defeatSpendsProtectionAndLeavesCompanionsUntouched() {
        var world = ruins(new RuinsSpec(Orders.TYPES.dragon(), new GoldReward(3000)));
        var hero = world.troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var guard = hero.state().troops().add(Orders.TYPES.spearman(), Side.RED, Orders.FIELD);
        var start = guard.state().withBonuses(hero.id(), List.of(Bonus.INVULNERABILITY));
        for (long seed = 0; seed < 32; seed++) {
            var game = Orders.advance(GameState.start(start, Side.RED, seed));
            var result = Orders.apply(game, Orders.to(RUINS, hero.id(), guard.id()));
            if (!result.world().ruinsTaken(RUINS)) {
                var survivor = result.world().unit(hero.id()).orElseThrow();
                assertEquals(0, survivor.remainingMovement());
                assertTrue(survivor.bonuses().isEmpty());
                assertEquals(12, result.world().unit(guard.id()).orElseThrow().remainingMovement());
                assertEquals(Orders.FIELD, result.world().troops().location(hero.id()).orElseThrow());
                Orders.unchanged(result, Go.INSTANCE);
                return;
            }
        }
        throw new AssertionError("Ожидалось хотя бы одно поражение");
    }

    @Test
    void recruitsOverflowToTheFirstFreeCellWithFullMovement() {
        var reward = new UnitsReward(Orders.TYPES.wizard(), 2);
        var world = ruins(new RuinsSpec(Orders.TYPES.wizard(), reward));
        var hero = world.troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var start = hero.state();
        for (int i = 0; i < 6; i++) {
            start = start.troops().add(Orders.TYPES.spearman(), Side.RED, Orders.FIELD).state();
        }
        var game = Orders.start(start);
        var members = game.world().troops().stackAt(Orders.FIELD).orElseThrow().members();
        var move = new MoveTo(Set.copyOf(members), RUINS);
        var won = Orders.apply(game, move);
        assertEquals(8, won.world().troops().stackAt(RUINS).orElseThrow().members().size());
        var overflow = won.world().troops().stackAt(new Cell(10, 9)).orElseThrow().members().getFirst();
        assertEquals(50, won.world().unit(overflow).orElseThrow().remainingMovement());
        assertEquals(2, won.snapshot().messages().reward().orElseThrow().joined());
    }

    private static WorldState ruins(RuinsSpec spec) {
        var map = Orders.map().place(new MapObject(MapObject.Type.RUINS, RUINS)).build();
        return new WorldState(map, Orders.castles(), Map.of(RUINS, spec));
    }
}
