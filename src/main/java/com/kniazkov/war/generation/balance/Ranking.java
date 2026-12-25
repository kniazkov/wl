package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.generation.balance.BalanceResult.Report;
import com.kniazkov.war.generation.balance.BalanceResult.Siege;
import com.kniazkov.war.generation.balance.BalanceResult.Start;
import com.kniazkov.war.generation.balance.BalanceResult.Timing;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/** Сравнение до первого различия. Большему ключу соответствует лучшая расстановка. */
final class Ranking implements Comparable<Ranking> {
    final Initiative initiative;
    private final Matching pairs;
    private final int[] key;
    private final int approach;
    private final int blocked;

    Ranking(int[][] any, int[][] likely, int approach, int blocked, int elephants) {
        this.approach = approach;
        this.blocked = blocked;
        var ordinary = new Terms(any);
        var captures = new Terms(likely);
        int deadline = captures.first == Board.NEVER ? Board.NEVER : captures.first + 1;
        pairs = Matching.find(likely, deadline);
        initiative = new Initiative(any, likely, deadline);
        key = new int[] {
            pairs.size(), captures.count,
            pairs.early(), captures.by(deadline),
            -Math.max(0, pairs.round() - deadline), -captures.excess(), -pairs.round(),
            initiative.early(), initiative.total(),
            ordinary.count, -ordinary.excess(), -ordinary.last,
            approach, -blocked, -elephants
        };
    }

    @Override
    public int compareTo(Ranking other) {
        return Arrays.compare(key, other.key);
    }

    Report report(List<Cell> origins, List<Map<Cell, Timing>> targets, List<List<Siege>> exits, List<Side> colors) {
        var starts = new ArrayList<Start>();
        for (int i = 0; i < colors.size(); i++) {
            var times = targets.get(i);
            int any = times.values().stream().flatMapToInt(t -> t.any().stream()).min().orElse(Board.NEVER);
            int likely = times.values().stream().flatMapToInt(t -> t.likely().stream()).min().orElse(Board.NEVER);
            int priority = initiative.priority(i, colors);
            starts.add(new Start(origins.get(i), times, Timing.of(any, likely), optional(priority), exits.get(i)));
        }
        return new Report(starts, pairs.size(), pairs.early(), optional(pairs.round()), optional(approach), blocked);
    }

    private OptionalInt optional(int round) {
        return round == Board.NEVER ? OptionalInt.empty() : OptionalInt.of(round);
    }

    private static final class Terms {
        private final int[] rounds;
        private final int count;
        private final int first;
        private final int last;

        private Terms(int[][] times) {
            rounds = Arrays.stream(times).mapToInt(row -> Arrays.stream(row).min().orElse(Board.NEVER)).toArray();
            var present = Arrays.stream(rounds).filter(value -> value != Board.NEVER).summaryStatistics();
            count = (int) present.getCount();
            first = present.getMin();
            last = count == 0 ? Board.NEVER : present.getMax();
        }

        private int by(int deadline) {
            return (int) Arrays.stream(rounds).filter(value -> value != Board.NEVER && value <= deadline).count();
        }

        private int excess() {
            return count == rounds.length ? Math.max(0, last - first - 1) : 0;
        }
    }
}
