package com.kniazkov.war.ai.composition;

import com.kniazkov.war.ai.projection.PresumedFighter;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Общая неизменяемая ветвь решения одного цвета, включая накопленные ограничения ресурсов.
 * @param position условная позиция
 * @param budget доказанный бюджет
 * @param reserved уже назначенные независимым действиям бойцы и носители
 */
public record ActionContext(PresumedPosition position, BranchBudget budget, Set<FighterRef> reserved) {
    /** Фиксирует уже занятые ресурсы. */
    public ActionContext {
        reserved = Set.copyOf(reserved);
    }

    /**
     * Начальное положение без вымышленной казны и назначенных ресурсов.
     * @param position модель отвечающего цвета
     * @return исходная общая ветвь
     */
    public static ActionContext start(PresumedPosition position) {
        return new ActionContext(position, new BranchBudget(position.knownGold(), 0), Set.of());
    }

    /**
     * Проверяет ресурсные ограничения, общность хода и неотрицательный баланс.
     * @param branch результат чистого расчёта очередного действия
     * @return возможность продолжить
     */
    public ActionStatus check(ActionBranch branch) {
        var next = branch.position();
        if (next.actor() != position.actor() || next.observer() != position.observer()
                || next.round() != position.round() || !next.map().equals(position.map())
                || !Collections.disjoint(reserved, branch.reserved()) || !retainsResources(next)) {
            return ActionStatus.IMPOSSIBLE;
        }
        return budget.afford(branch.cash().expense());
    }

    private boolean retainsResources(PresumedPosition next) {
        // Старая идентичность не исчезает и не выдаётся заново. Даже если новый тип
        // действий позже добавит полученных воинов, он не может воскресить погибших.
        if (!next.roster().identities().entrySet().containsAll(position.roster().identities().entrySet())) {
            return false;
        }
        if (!newIdentities(next)) {
            return false;
        }
        for (var ref : position.roster().identities().values()) {
            var before = position.roster().fighter(ref);
            var after = next.roster().fighter(ref);
            if (after.isPresent() && (before.isEmpty() || !sameFighter(before.orElseThrow(), after.orElseThrow()))) {
                return false;
            }
            if (reserved.contains(ref) && !before.equals(after)) {
                return false;
            }
        }
        return true;
    }

    private boolean newIdentities(PresumedPosition next) {
        var old = position.roster().identities();
        return next.roster().identities().entrySet().stream().filter(entry -> !old.containsKey(entry.getKey()))
                .allMatch(entry -> entry.getValue() instanceof FighterRef.Recruited recruit
                        && next.roster().fighter(recruit).map(fighter -> fighter.model().owner() == position.actor()
                        && fighter.model().type() == recruit.type()).orElse(true));
    }

    private static boolean sameFighter(PresumedFighter before, PresumedFighter after) {
        var a = before.model();
        var b = after.model();
        return a.id().equals(b.id()) && a.type() == b.type() && a.owner() == b.owner()
                && b.remainingMovement() <= a.remainingMovement();
    }

    /**
     * Продолжает ту же условную ветвь, не изменяя её предшественника.
     * @param branch проверенное изменение
     * @return положение и ресурсы после действия
     */
    public ActionContext apply(ActionBranch branch) {
        if (check(branch) != ActionStatus.AVAILABLE) {
            throw new IllegalArgumentException("Несовместимое условное действие");
        }
        var used = new HashSet<>(reserved);
        used.addAll(branch.reserved());
        return new ActionContext(branch.position(), budget.apply(branch.cash()), used);
    }

    /** {@return закончилась ли партия для отвечающего цвета} */
    public boolean terminal() {
        return position.active().size() <= 1 || !position.active().contains(position.actor());
    }
}
