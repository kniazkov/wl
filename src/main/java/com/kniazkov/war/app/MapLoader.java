package com.kniazkov.war.app;

import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.ui.map.MapPage;
import java.io.IOException;
import java.util.EnumSet;
import java.util.function.Consumer;

/** Передаёт в окно только подтверждённую позицию человека, его казну и прогноз на следующий раунд. */
final class MapLoader {
    private static final EnumSet<TurnPhase> START = EnumSet.of(TurnPhase.PAYROLL, TurnPhase.MOVEMENT,
            TurnPhase.ASSESSMENT, TurnPhase.RECRUITMENT);

    private MapLoader() {
    }

    static MapPage open(SavedGames games, long number, Consumer<SaveFailure> failure,
                        Runnable menu) throws IOException {
        try (var queue = games.open(number, failure)) {
            var current = queue.current();
            while (current.game().turn().round() == 1 && START.contains(current.game().turn().phase())) {
                var result = queue.advance(current).toCompletableFuture().join();
                if (!result.changed()) {
                    throw new IOException("Не удалось завершить подготовку первого раунда");
                }
                current = queue.current();
            }
            var human = current.game().snapshot().human();
            var player = current.forPlayer(human);
            var economy = current.game().world().economy();
            var budget = economy.forecast(human, player.round());
            return new MapPage(number, player, economy.of(human).gold(), budget, menu);
        }
    }
}
