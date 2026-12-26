package com.kniazkov.war.session;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.offense.OffensiveBudget;
import com.kniazkov.war.ai.offense.SingleOffensePass;
import com.kniazkov.war.ai.offense.SingleOffenseQuery;
import com.kniazkov.war.ai.offense.SingleOffenseResult;
import com.kniazkov.war.ai.offense.StrikeStatus;
import com.kniazkov.war.ai.offense.TargetStrikes;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.PresumedStrengthPass;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.response.InitialResponsePass;
import com.kniazkov.war.ai.response.ResponseEvaluation;
import com.kniazkov.war.ai.response.ResponseOutcome;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import com.kniazkov.war.ai.response.ResponseQuery;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.combat.PlacedFighter;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P14: отдельные квоты целей, общая оценка и проверяемые реальные удары. */
final class SingleOffenseTest {
    private static final Cell NEAR = new Cell(25, 28);
    private static final Cell FIELD = new Cell(11, 10);

    @Test
    void mandatoryCastleReceivesOwnBudgetEvenWithZeroOrdinaryAttempts() {
        var game = Orders.start(world(false));
        var snapshot = game.snapshot();
        var position = StrikeSeriesTest.model(game);
        var result = generate(position, 0, 1);
        var castle = search(result, Orders.ENEMY);
        var field = search(result, FIELD);
        assertTrue(castle.target().required());
        assertEquals(1, castle.count(StrikeStatus.AVAILABLE));
        assertEquals(0, field.attempts().size());
        assertTrue(field.count(StrikeStatus.OMITTED) > 0);
        assertTrue(castle.count(StrikeStatus.OMITTED) > 0);
        assertEquals(1, result.proposals().size());
        assertEquals(Set.of(Orders.ENEMY), result.proposals().getFirst().requiredTargets());
        assertEquals(PresumedStrengthPass.INSTANCE.analyze(position), result.strength());
        var evaluated = (ActionEvaluation.Available) result.actions().getFirst()
                .evaluate(ActionContext.start(position));
        assertEquals(result.proposals().getFirst(), evaluated.proposal());
        assertEquals(snapshot, game.snapshot());
        // Реальная команда захватывает пустой замок; исход модели соответствует тому же действию.
        var ids = game.world().troops().stackAt(NEAR).orElseThrow().members();
        var waiting = Orders.apply(game, Orders.to(Orders.ENEMY,
                ids.toArray(com.kniazkov.war.core.unit.UnitId[]::new)));
        var after = Orders.apply(waiting, Go.INSTANCE);
        assertEquals(Side.RED, after.world().castles().at(Orders.ENEMY).owner());
        assertTrue(evaluated.branches().stream().allMatch(branch ->
                branch.position().ownerAt(Orders.ENEMY).orElseThrow() == Side.RED));
        assertTrue(result.proposals().getFirst().evaluation() instanceof ResponseEvaluation.Outcomes);
    }

    @Test
    void validFieldAttackUsesCommonScoringWithoutPrematureTruncation() {
        var position = StrikeSeriesTest.model(Orders.start(world(false)));
        var result = generate(position, 1, 1);
        var field = search(result, FIELD);
        assertEquals(1, field.count(StrikeStatus.AVAILABLE));
        assertEquals(2, result.proposals().size());
        var proposals = new ArrayList<>(result.proposals());
        proposals.add(new ResponseProposal("none", ResponsePlan.NONE, new ResponseEvaluation.Outcomes(List.of(
                new ResponseOutcome(BigDecimal.ONE, Map.of(), ResponseOutcome.End.CONTINUES))), Set.of(), Set.of()));
        var forecast = InitialResponsePass.INSTANCE.analyze(new ResponseQuery(position.actor(),
                result.strength().score().total(), position.active(), proposals, ResponseQuery.Mode.COMPLETE));
        var castle = forecast.options().stream().filter(option ->
                option.candidate().plan().target().filter(Orders.ENEMY::equals).isPresent()).findFirst().orElseThrow();
        assertEquals(2 * Math.max(50, result.strength().score().total()), castle.score().orElseThrow().value());
        assertEquals(3, forecast.included().size());
    }

    @Test
    void impossibleExhaustedFighterAndUnconfirmedRouteAndOmittedAreDistinct() {
        var map = Orders.map().terrain(new Cell(10, 9), Terrain.MOUNTAINS)
                .terrain(new Cell(11, 9), Terrain.MOUNTAINS).terrain(new Cell(12, 9), Terrain.MOUNTAINS)
                .terrain(new Cell(10, 10), Terrain.MOUNTAINS).terrain(new Cell(12, 10), Terrain.MOUNTAINS)
                .terrain(new Cell(10, 11), Terrain.MOUNTAINS).terrain(new Cell(11, 11), Terrain.MOUNTAINS)
                .terrain(new Cell(12, 11), Terrain.MOUNTAINS).build();
        var world = new WorldState(map, Orders.castles());
        var red = world.troops().add(TYPES.spearman(), Side.RED, NEAR);
        var blue = red.state().troops().add(TYPES.spearman(), Side.BLUE, FIELD);
        var initial = StrikeSeriesTest.model(Orders.start(blue.state()));
        var unknown = search(generate(initial, 1, 1), FIELD);
        assertEquals(1, unknown.count(StrikeStatus.UNKNOWN));
        assertEquals(0, unknown.count(StrikeStatus.IMPOSSIBLE));
        var fighter = initial.roster().stack(NEAR).getFirst();
        var exhausted = initial.advance(ProjectionDelta.movement(List.of(new PlacedFighter(
                fighter.model().withRemainingMovement(0), NEAR))));
        var rejected = search(generate(exhausted, 1, 1), Orders.ENEMY);
        assertEquals(1, rejected.count(StrikeStatus.IMPOSSIBLE));
        assertEquals(0, rejected.count(StrikeStatus.UNKNOWN));
        assertEquals(0, rejected.count(StrikeStatus.AVAILABLE));
        assertEquals(1, search(generate(initial, 0, 1), FIELD).count(StrikeStatus.OMITTED));
    }

    @Test
    void hiddenCharacteristicsAndInsertionOrderDoNotChangeAvailableActions() {
        var game = Orders.start(world(false));
        var position = StrikeSeriesTest.model(game);
        var original = generate(position, 2, 2);
        var hero = game.world().troops().stackAt(NEAR).orElseThrow().members().stream()
                .filter(id -> game.world().unit(id).orElseThrow().type() == TYPES.knight()).findFirst().orElseThrow();
        var changed = game.world().withBonuses(hero, List.of(Bonus.FLIGHT, Bonus.COMMAND_4))
                .withRemainingMovement(hero, 0).economy().credit(Side.RED, 900);
        var hidden = game.pickups().afterEvent(Side.RED, changed, List.of());
        assertEquals(original, generate(StrikeSeriesTest.model(hidden), 2, 2));
        assertEquals(original, generate(StrikeSeriesTest.model(Orders.start(world(true))), 2, 2));
        assertFalse(original.actions().isEmpty());
    }

    private static WorldState world(boolean reverse) {
        var first = Orders.world().troops().add(reverse ? TYPES.knight() : TYPES.griffin(), Side.RED, NEAR);
        var second = first.state().troops().add(reverse ? TYPES.griffin() : TYPES.knight(), Side.RED, NEAR);
        var field = second.state().troops().add(TYPES.catapult(), Side.RED, Orders.FIELD);
        return field.state().troops().add(TYPES.spearman(), Side.BLUE, FIELD).state();
    }

    private static SingleOffenseResult generate(PresumedPosition position, int ordinary, int mandatory) {
        return SingleOffensePass.INSTANCE.analyze(new SingleOffenseQuery(position, new OffensiveBudget(ordinary,
                mandatory)));
    }

    private static TargetStrikes search(SingleOffenseResult result, Cell target) {
        return result.targets().stream().filter(item -> item.target().cell().equals(target)).findFirst().orElseThrow();
    }
}
