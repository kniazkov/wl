package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.generation.balance.BalanceResult.Failure;
import com.kniazkov.war.generation.balance.BalanceResult.Timing;
import com.kniazkov.war.generation.content.ContentResult;
import com.kniazkov.war.generation.content.ContentResult.Ready;
import com.kniazkov.war.generation.placement.PlacementResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Повторные проверки на итоговой карте. Считаем пути один раз для одинаковых способов движения. */
final class Review {
    private final Ready content;
    private final List<Cell> starts;
    private final Board board;
    private final Districts districts;
    private final List<Approaches> paths;
    private final int number;

    private Review(int number, Ready content) {
        this.number = number;
        this.content = content;
        board = new Board(content.roads().map());
        var placement = content.roads().placement();
        starts = placement.starts();
        districts = new Districts(board, placement.terrain().land());
        var march = new March(board);
        paths = starts.stream().map(start -> new Approaches(board, march, start, starts)).toList();
    }

    static Attempt check(int number, ContentResult result) {
        return switch (result) {
            case Ready ready -> new Review(number, ready).compare();
            case ContentResult.Failure failure -> new Attempt.Rejected(number, Failure.valueOf(failure.name()));
            case ContentResult.Rejected rejected -> new Attempt.Rejected(number, reason(rejected.reason().reason()));
        };
    }

    private static Failure reason(PlacementResult rejection) {
        return switch (rejection) {
            case PlacementResult.Failure failure -> Failure.valueOf(failure.name());
            case PlacementResult.Rejected rejected -> Failure.valueOf(rejected.reason().name());
            case PlacementResult.Ready ignored -> throw new IllegalArgumentException("Расстановка не отклонена");
        };
    }

    private Attempt compare() {
        var accepted = new ArrayList<Candidate>();
        var refusals = new Refusals();
        for (int i = 0; i < content.variants().size(); i++) {
            switch (inspect(i)) {
                case Attempt.Rejected rejected -> refusals.add(rejected.reason());
                case Attempt.Accepted result -> accepted.addAll(result.candidates());
            }
        }
        return accepted.isEmpty() ? new Attempt.Rejected(number, refusals.main())
                : new Attempt.Accepted(number, accepted);
    }

    private Attempt inspect(int index) {
        var variant = content.variants().get(index);
        int nearest = Board.NEVER;
        for (int i = 0; i < starts.size(); i++) {
            var companion = variant.castles().get(starts.get(i)).spec().startingCompanion();
            nearest = Math.min(nearest, paths.get(i).approach(companion));
            if (nearest < 3) {
                return new Attempt.Rejected(number, Failure.DISTANCE);
            }
            if (paths.get(i).earlyRuins(companion)) {
                return new Attempt.Rejected(number, Failure.EARLY_RUINS);
            }
        }
        var access = new Access(board, districts, starts, variant);
        var failure = access.check();
        if (failure.isPresent()) {
            return new Attempt.Rejected(number, failure.orElseThrow());
        }
        var targets = paths.stream().map(path -> path.targets(variant)).toList();
        int blocked = districts.blocked() * starts.size();
        var ranking = new Ranking(matrix(targets, false), matrix(targets, true), nearest, blocked,
                variant.startingElephants());
        var candidate = new Candidate(number, content, index, ranking, targets, access.exits());
        return new Attempt.Accepted(number, List.of(candidate));
    }

    private int[][] matrix(List<Map<Cell, Timing>> targets, boolean likely) {
        int[][] result = new int[targets.size()][];
        for (int i = 0; i < targets.size(); i++) {
            result[i] = targets.get(i).values().stream()
                    .mapToInt(timing -> (likely ? timing.likely() : timing.any()).orElse(Board.NEVER)).toArray();
        }
        return result;
    }
}
