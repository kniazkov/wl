package com.kniazkov.war.engine.combat;

import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.ruins.BonusReward;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.view.MessageView;
import com.kniazkov.war.engine.movement.Detachment;
import com.kniazkov.war.engine.state.March;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.combat.Duel;
import com.kniazkov.war.rules.production.ReleasePlanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;

/** Поединок в руинах и выдача ровно одной награды до показа результата. */
public final class Exploration {
    private final Detachment group;
    private final Cell site;
    private final Unit knight;

    /**
     * Выбирает последнего рыцаря по исходному порядку стека.
     * @param group выбранные участники без кораблей
     * @param site соседние охраняемые руины
     */
    public Exploration(Detachment group, Cell site) {
        this.group = group;
        this.site = site;
        knight = group.units().stream().filter(unit -> unit.type().canCarryBonuses()).toList().getLast();
    }

    /**
     * Разыгрывает поединок и выдаёт награду при победе.
     * @param random поток боя
     * @return результат для ядра и сообщение победителю
     */
    public Outcome resolve(RandomGenerator random) {
        var world = group.board().world();
        var spec = world.ruins().at(site);
        boolean won = Duel.INSTANCE.explores(knight, group.units(), spec.guard().strength(), random);
        var fight = new MoveEvent.Fight(group.side(), site, Owner.NEUTRAL, List.of(knight.type()),
                List.of(spec.guard()), List.of(new MoveEvent.Defeat(!won, 0, List.of())));
        if (!won) {
            var loss = world.troops().cancel(group.side(), group.ids());
            loss = Losses.defeat(loss, knight, site);
            if (loss.unit(knight.id()).isPresent()) {
                loss = loss.withRemainingMovement(knight.id(), 0);
            }
            loss = Losses.check(loss, group.origin()).economy().review(group.side());
            return new Outcome(loss, Optional.empty(), fight);
        }
        var taken = new March(group.pay().withRuinsTaken(site)).arrive(group.side(), group.ids(), site);
        var reward = spec.reward();
        var paid = switch (reward) {
            case GoldReward gold -> taken.economy().credit(group.side(), gold.amount());
            case BonusReward bonus -> give(taken, bonus);
            case UnitsReward units -> place(taken, units);
        };
        int joined = Math.toIntExact(paid.snapshot().nextUnitId().value() - taken.snapshot().nextUnitId().value());
        return new Outcome(paid, Optional.of(new MessageView.Reward(site, reward, joined)), fight);
    }

    private WorldState give(WorldState world, BonusReward reward) {
        var bonuses = new ArrayList<>(knight.bonuses());
        bonuses.add(reward.bonus());
        return world.withBonuses(knight.id(), bonuses);
    }

    private WorldState place(WorldState world, UnitsReward units) {
        var next = world;
        for (int i = 0; i < units.count(); i++) {
            var position = ReleasePlanner.INSTANCE.atRuins(next.castles().releaseView(), group.side(),
                    site, units.type());
            if (position.isEmpty()) {
                break;
            }
            next = next.troops().add(units.type(), group.side(), position.orElseThrow()).state();
        }
        return next;
    }

    /**
     * Результат единственной попытки обследования.
     * @param world итог поединка
     * @param fight ход поединка рыцаря и стража
     * @param reward сообщение при победе
     */
    public record Outcome(WorldState world, Optional<MessageView.Reward> reward, MoveEvent.Fight fight) {
    }
}
