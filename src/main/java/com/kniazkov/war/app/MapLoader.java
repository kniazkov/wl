package com.kniazkov.war.app;

import com.kniazkov.war.core.economy.Budget;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.CastleProductionView;
import com.kniazkov.war.engine.movement.Detachment;
import com.kniazkov.war.engine.movement.Itinerary;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.ui.map.MapState;
import com.kniazkov.war.ui.menu.ProgressStatus;
import java.io.IOException;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

/** Владеет очередью от открытия до выхода с карты. Открытие и закрытие идут в потоке профиля. */
final class MapLoader implements AutoCloseable {
    private static final EnumSet<TurnPhase> START = EnumSet.of(TurnPhase.PAYROLL, TurnPhase.MOVEMENT,
            TurnPhase.ASSESSMENT, TurnPhase.RECRUITMENT);
    private volatile CommandQueue queue;
    private volatile boolean stopped;

    CommandQueue open(SavedGames games, long number, Consumer<SaveFailure> failure) throws IOException {
        return open(games, number, failure, ignored -> { });
    }

    CommandQueue open(SavedGames games, long number, Consumer<SaveFailure> failure,
                      Consumer<ProgressStatus> progress) throws IOException {
        close();
        requireOpening();
        progress.accept(ProgressStatus.unknown("progress.read"));
        queue = games.open(number, failure);
        try {
            requireOpening();
            var current = queue.current();
            while (current.game().turn().round() == 1 && START.contains(current.game().turn().phase())) {
                requireOpening();
                var stage = OpeningStage.of(current.game());
                progress.accept(stage);
                var result = queue.advance(current, inner -> progress.accept(stage.withAssessment(inner)),
                        () -> progress.accept(ProgressStatus.unknown("progress.savePosition")))
                        .toCompletableFuture().join();
                if (!result.changed()) {
                    throw new IOException("Не удалось завершить подготовку первого раунда");
                }
                requireOpening();
                progress.accept(stage.completed());
                current = queue.current();
            }
            requireOpening();
            progress.accept(ProgressStatus.unknown("progress.map"));
            return queue;
        } catch (IOException | RuntimeException problem) {
            close();
            throw problem;
        }
    }

    // Окно может закрыться и до чтения файла, и до публикации созданной очереди.
    void cancelOpening() {
        stopped = true;
        Optional.ofNullable(queue).ifPresent(CommandQueue::cancelPreparation);
    }

    private void requireOpening() {
        if (stopped) {
            throw new CancellationException("Открытие партии отменено");
        }
    }

    static MapState state(SessionPosition current) {
        var game = current.game();
        var player = current.screen();
        if (player.key().spectator()) {
            return new MapState(player, 0, new Budget(0, 0), Map.of(), game.turn().side(),
                    game.snapshot().observing(), ids -> false);
        }
        var focus = player.key().observer();
        var economy = game.world().economy();
        var castles = new HashMap<Cell, CastleProductionView>();
        if (player.canIssueOrders()) {
            for (var cell : player.inspection().ownCastleCells()) {
                game.castleProduction(cell).view(focus).ifPresent(view -> castles.put(cell, view));
            }
        }
        return new MapState(player, economy.of(focus).gold(), economy.forecast(focus, player.round()),
                castles, game.turn().side(), game.snapshot().observing(),
                ids -> player.canIssueOrders() && Detachment.select(game.world(), focus, ids)
                        .map(Itinerary::new).filter(Itinerary::canAct).isPresent());
    }

    @Override
    public void close() {
        if (queue != null) {
            queue.awaitClosed();
            queue = null;
        }
    }
}
