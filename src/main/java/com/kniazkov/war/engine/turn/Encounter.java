package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.engine.combat.Battle;
import com.kniazkov.war.engine.combat.Exploration;
import com.kniazkov.war.engine.movement.Detachment;
import com.kniazkov.war.engine.random.GameRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Запускает бой только по явной команде. Состояние генератора входит в ту же запись, что и результат. */
final class Encounter {
    private Encounter() {
    }

    static GameState resolve(GameState game, Detachment group, Cell target, List<MoveEvent> events) {
        var random = game.snapshot().random();
        if (group.board().guarded(target)) {
            var draw = random.forCombat(new Exploration(group, target)::resolve);
            var outcome = draw.value();
            events.add(outcome.fight());
            var before = ObservedDecisions.encounter(advance(game, draw.random()), group, target);
            if (outcome.reward().isPresent() && game.snapshot().isHuman(group.side())) {
                var turn = TurnState.forSide(game.turn().round(), TurnPhase.RUINS_REWARD, group.side());
                var messages = new RoundMessages(List.of(), List.of(), Optional.empty(), outcome.reward());
                var pending = before.pickups().afterSites(outcome.world(), List.of(target));
                return before.transition(outcome.world(), turn, messages, draw.random(),
                        game.snapshot().recruitment(), pending);
            }
            return before.pickups().afterEvent(group.side(), outcome.world(), List.of(target));
        }
        var draw = random.forCombat(new Battle(group, target)::resolve);
        var before = ObservedDecisions.encounter(advance(game, draw.random()), group, target);
        var fight = draw.value().fight();
        fight.ifPresent(events::add);
        if (group.board().castle(target) && fight.isPresent()) {
            before = before.withHistory(game.snapshot().fronts().fought(fight.orElseThrow(), game.turn().round()),
                    before.snapshot().habits());
        }
        var world = draw.value().world();
        var sites = new ArrayList<Cell>();
        sites.add(target);
        for (var unit : group.board().units(target)) {
            world.troops().location(unit.id()).filter(site -> !site.equals(target)).ifPresent(sites::add);
        }
        return before.pickups().afterEvent(group.side(), world, sites);
    }

    private static GameState advance(GameState game, GameRandom random) {
        return game.transition(game.world(), game.turn(), RoundMessages.EMPTY, random, game.snapshot().recruitment());
    }
}
