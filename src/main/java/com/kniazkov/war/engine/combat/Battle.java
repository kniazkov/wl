package com.kniazkov.war.engine.combat;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.movement.Detachment;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.combat.Duel;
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
     * @return позиция после занятия цели либо поражения
     */
    public WorldState resolve(RandomGenerator random) {
        while (!attack.empty() && !defense.empty()) {
            boolean won = Duel.INSTANCE.wins(attack.line(), defense.line(), fort, random);
            var losers = won ? defense : attack;
            world = Losses.defeat(world, losers.defeated(), target);
            if (!world.map().hasGround(target)) {
                var fallen = Losses.unsupported(world, target, losers.line());
                losers.remove(fallen);
                world = Losses.fall(world, target, fallen);
            }
        }
        if (defense.empty()) {
            world = new Occupation(group, target).capture(world, attack.survivors(), defense.saved());
        }
        world = Losses.check(world, group.origin()).economy().review(group.side());
        if (group.board().world().troops().ownerAt(target).orElseThrow() instanceof Side opponent) {
            world = world.economy().review(opponent);
        }
        return world;
    }
}
