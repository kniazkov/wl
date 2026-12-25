package com.kniazkov.war.engine.combat;

import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.engine.movement.Detachment;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.combat.Duel;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.random.RandomGenerator;

/** Одна серия поединков, включая потери при падении и отступление защитников. */
public final class Battle {
    private final Detachment group;
    private final Cell target;
    private final CombatLine attack;
    private final CombatLine defense;
    private final OptionalInt fort;
    private WorldState world;

    /**
     * Формирует две очереди и списывает очки участников атаки.
     * @param group атакующие с проверенным запасом движения
     * @param target место боя
     */
    public Battle(Detachment group, Cell target) {
        this.group = group;
        this.target = target;
        world = group.pay().troops().cancel(group.side(), group.ids());
        boolean ground = world.map().hasGround(target);
        attack = new CombatLine(group.units(), ground);
        defense = new CombatLine(group.board().units(target), ground);
        fort = group.board().castle(target)
                ? OptionalInt.of(world.castles().at(target).fortification()) : OptionalInt.empty();
    }

    /**
     * Проводит поединки до исчерпания одной из очередей.
     * @param random только поток боёв
     * @return позиция после боя и его ход
     */
    public Outcome resolve(RandomGenerator random) {
        var attackers = attack.line();
        var defenders = defense.line();
        var duels = new ArrayList<MoveEvent.Defeat>();
        while (!attack.empty() && !defense.empty()) {
            boolean won = Duel.INSTANCE.wins(attack.line(), defense.line(), fort, random);
            duels.add(defeat(won ? defense : attack, won ? defenders : attackers));
        }
        if (defense.empty()) {
            world = new Occupation(group, target).capture(world, attack.survivors(), defense.saved());
        }
        world = Losses.check(world, group.origin()).economy().review(group.side());
        if (group.board().world().troops().ownerAt(target).orElseThrow() instanceof Side opponent) {
            world = world.economy().review(opponent);
        }
        if (duels.isEmpty()) {
            return new Outcome(world, Optional.empty());
        }
        var fight = new MoveEvent.Fight(group.side(), target, defenders.getFirst().owner(),
                attackers.stream().map(Unit::type).toList(), defenders.stream().map(Unit::type).toList(), duels);
        return new Outcome(world, Optional.of(fight));
    }

    private MoveEvent.Defeat defeat(CombatLine losers, List<Unit> initial) {
        var lost = losers.defeated();
        world = Losses.defeat(world, lost, target);
        List<Unit> fallen = List.of();
        if (!world.map().hasGround(target)) {
            fallen = Losses.unsupported(world, target, losers.line());
            losers.remove(fallen);
            world = Losses.fall(world, target, fallen);
        }
        return new MoveEvent.Defeat(losers == attack, initial.indexOf(lost),
                fallen.stream().map(initial::indexOf).toList());
    }

    /**
     * Итог атаки.
     * @param world новая позиция
     * @param fight ход боя, отсутствует при захвате пустого замка
     */
    public record Outcome(WorldState world, Optional<MoveEvent.Fight> fight) {
    }
}
