package com.kniazkov.war.ai.knights;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Распределение всех доступных предметов в месте встречи. Порядок обхода не зависит от времени расчёта. */
final class Division {
    private static final int LIMIT = 50_000;
    private static final int MAX_DEPTH = 32;
    private static final Bonus SHIELD = Bonus.INVULNERABILITY;
    private static final Comparator<Bonus> PRIORITY = Comparator.comparing((Bonus item) -> item == SHIELD)
            .thenComparingInt(Bonus::command).thenComparingInt(Bonus::value).reversed()
            .thenComparing(Comparator.naturalOrder());
    private final List<Share> shares = new ArrayList<>();
    private final List<Bonus> pool;
    private final int field;
    private final int minimum;
    private int visited;
    private Balance best;
    private Map<UnitId, List<Bonus>> result;

    Division(Meeting meeting, Function<Unit, KnightTask> tasks) {
        pool = new ArrayList<>(meeting.bag());
        for (var knight : meeting.knights()) {
            var share = new Share(knight, tasks.apply(knight));
            shares.add(share);
            for (var bonus : knight.bonuses()) {
                if (share.task().pinned(bonus)) {
                    share.add(bonus);
                } else {
                    pool.add(bonus);
                }
            }
        }
        field = (int) shares.stream().filter(share -> share.task().field()).count();
        minimum = Collections.frequency(pool, SHIELD) / shares.size();
        if (meeting.bag().isEmpty()) {
            considerCurrent(meeting.knights());
        }
        pool.sort(PRIORITY);
        for (var share : shares) {
            for (int i = 0; i < minimum; i++) {
                share.add(SHIELD);
            }
        }
        pool.subList(0, minimum * shares.size()).clear();
    }

    private void considerCurrent(List<Unit> knights) {
        for (int i = 0; i < knights.size(); i++) {
            var share = shares.get(i);
            knights.get(i).bonuses().stream().filter(item -> !share.task().pinned(item)).forEach(share::add);
        }
        if (shares.stream().allMatch(share -> share.shields() >= minimum && share.shields() <= minimum + 1)) {
            consider();
        }
        for (int i = 0; i < knights.size(); i++) {
            var share = shares.get(i);
            knights.get(i).bonuses().stream().filter(item -> !share.task().pinned(item)).forEach(share::remove);
        }
    }

    Map<UnitId, List<Bonus>> split() {
        var recipients = new ArrayList<Share>();
        for (var bonus : pool) {
            var recipient = choose(bonus);
            recipient.add(bonus);
            recipients.add(recipient);
        }
        consider();
        if (pool.size() <= MAX_DEPTH) {
            for (int i = 0; i < pool.size(); i++) {
                recipients.get(i).remove(pool.get(i));
            }
            search(0, 0);
        }
        return result;
    }

    /** Начинаем с полного допустимого варианта даже для большого гарнизона с богатой добычей. */
    private Share choose(Bonus bonus) {
        Share chosen = null;
        Balance highest = null;
        for (var share : shares) {
            if (bonus == SHIELD && share.shields() > minimum) {
                continue;
            }
            share.add(bonus);
            var score = new Balance(shares, field);
            // Начальный вариант не зависит от владельцев. Сохранение вещей сравним у полных вариантов.
            if (highest == null || score.compareBenefit(highest) > 0) {
                highest = score;
                chosen = share;
            }
            share.remove(bonus);
        }
        return chosen;
    }

    /** У одинаковых вещей получатели идут по номерам, у остатка «Неуязвимости» они ещё и различны. */
    private void search(int index, int start) {
        if (index == pool.size()) {
            consider();
            return;
        }
        var item = pool.get(index);
        boolean repeated = index + 1 < pool.size() && pool.get(index + 1) == item;
        for (int i = start; i < shares.size() && visited < LIMIT; i++) {
            visited++;
            var share = shares.get(i);
            share.add(item);
            int next = item == SHIELD ? i + 1 : i;
            search(index + 1, repeated ? next : 0);
            share.remove(item);
        }
    }

    private void consider() {
        var score = new Balance(shares, field);
        if (best == null || score.compareTo(best) > 0) {
            best = score;
            var winner = new HashMap<UnitId, List<Bonus>>();
            for (var share : shares) {
                winner.put(share.id(), share.items());
            }
            result = Map.copyOf(winner);
        }
    }
}
