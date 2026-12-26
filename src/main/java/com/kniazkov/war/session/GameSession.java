package com.kniazkov.war.session;

import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.Computation;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.AssessmentProgress;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.strength.RoundStrength;
import com.kniazkov.war.core.view.StrengthAssessment;
import com.kniazkov.war.engine.turn.CommandExecution;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.engine.turn.RoundProgress;
import com.kniazkov.war.session.command.CommandProcessor;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Владелец подтверждённой позиции партии и одного перехода, ожидающего записи.
 * Подготовка и подтверждение последовательны. Во время записи читатели видят прежнюю позицию.
 */
public final class GameSession {
    private volatile SessionPosition current;
    private SessionPosition pending;
    private final StrengthAssessment assessment;

    /**
     * Открывает сеанс для новой или загруженной партии.
     * @param game начальная позиция
     */
    public GameSession(GameState game) {
        this(game, StrengthAssessment.NONE);
    }

    /**
     * Открывает сеанс с подключённым расчётом оценок начала раунда.
     * @param game начальная позиция
     * @param assessment анализатор только открытых сведений
     */
    public GameSession(GameState game, StrengthAssessment assessment) {
        this.assessment = Objects.requireNonNull(assessment, "assessment");
        current = new SessionPosition(game);
    }

    /** {@return последняя подтверждённая позиция вместе с представлениями всех сторон} */
    public SessionPosition current() {
        return current;
    }

    /**
     * Обрабатывает очередную команду. Если нужна запись, результат будет доступен при подтверждении.
     * @param sender сторона отправителя по данным сеанса
     * @param request запрос игрока
     * @return отказ или результат без изменений, пустой результат до подтверждения записи
     * @throws IllegalStateException если предыдущий переход ещё не записан
     * @see #pendingSave()
     * @see #confirm(GameSnapshot)
     */
    public synchronized Optional<CommandResult> prepare(Side sender, CommandRequest request) {
        requireReady();
        return stage(CommandProcessor.INSTANCE.prepare(current, sender, request));
    }

    /**
     * Проводит очередной служебный этап только для той позиции, на которой завершён расчёт.
     * @param expected позиция этого сеанса до перехода
     * @return отказ или пустое значение до записи результата
     */
    public Optional<CommandResult> advance(SessionPosition expected) {
        return advance(expected, AssessmentProgress.IGNORE);
    }

    /**
     * Проводит служебный этап с событиями расчёта только текущей операции.
     * @param expected позиция до перехода
     * @param progress синхронный получатель открытых счётчиков оценки
     * @return отказ или пустой результат до записи
     */
    public synchronized Optional<CommandResult> advance(SessionPosition expected,
                                                       Consumer<AssessmentProgress> progress) {
        Objects.requireNonNull(progress, "progress");
        requireReady();
        if (current != Objects.requireNonNull(expected, "expected")) {
            return Optional.of(new CommandResult.Rejected(RejectionReason.STALE_POSITION));
        }
        var game = current.game();
        if (game.turn().phase() == TurnPhase.ASSESSMENT) {
            var side = game.turn().side().orElseThrow();
            var position = current.forPlayer(side);
            // Повторный расчёт уже записанного раунда не заменяет начальные оценки.
            var score = position.strengthHistory().containsKey(position.round())
                    ? Optional.<RoundStrength>empty()
                    : assess(position, progress);
            Computation.checkpoint();
            return stage(RoundProgress.INSTANCE.advance(game, score));
        }
        return stage(RoundProgress.INSTANCE.advance(game));
    }

    private Optional<RoundStrength> assess(PlayerPosition position,
                                           Consumer<AssessmentProgress> progress) {
        try (var delivery = new AssessmentDelivery(progress)) {
            return assessment.assess(position, delivery);
        }
    }

    /**
     * Для зрителя доступно только подтверждённое завершение наблюдения.
     * @param request запрос с ключом экрана
     * @return немедленный отказ либо пустой результат до записи перехода
     */
    public synchronized Optional<CommandResult> prepareScreen(CommandRequest request) {
        requireReady();
        return stage(CommandProcessor.INSTANCE.screen(current, request));
    }

    private void requireReady() {
        if (pending != null) {
            throw new IllegalStateException("Предыдущий переход ожидает записи");
        }
    }

    private Optional<CommandResult> stage(CommandExecution execution) {
        if (!execution.result().changed()) {
            return Optional.of(execution.result());
        }
        pending = current.next(execution.state(), execution.events());
        return Optional.empty();
    }

    /**
     * При повторной попытке записи возвращает тот же снимок без повторного исполнения команды.
     * @return снимок для записи или пустой результат при отсутствии перехода
     */
    public synchronized Optional<GameSnapshot> pendingSave() {
        return pending == null ? Optional.empty() : Optional.of(pending.game().snapshot());
    }

    /**
     * Публикует подготовленную позицию после успешного автосохранения.
     * @param saved исходный экземпляр снимка, запись которого подтверждена
     * @return результат исполненной команды для отправителя
     * @throws IllegalStateException если запись не ожидается или подтверждён другой снимок
     */
    public synchronized CommandResult confirm(GameSnapshot saved) {
        Objects.requireNonNull(saved, "saved");
        if (pending == null || pending.game().snapshot() != saved) {
            throw new IllegalStateException("Подтверждение не относится к ожидающей записи");
        }
        current = pending;
        pending = null;
        return CommandResult.Applied.INSTANCE;
    }
}
