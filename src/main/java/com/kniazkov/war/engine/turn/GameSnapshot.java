package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.engine.random.GameRandom;
import com.kniazkov.war.engine.recruitment.RecruitmentState;
import com.kniazkov.war.engine.state.WorldSnapshot;
import com.kniazkov.war.engine.state.WorldState;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Одна точка возобновления раунда. География партии общая для всех её снимков.
 *
 * @param world позиция после всех завершённых действий
 * @param turn следующее действие в этой позиции
 * @param human цвет человека, в том числе после выбытия, либо пусто при наблюдении с начала
 * @param messages оставшиеся сообщения и предложение, ожидающее решения
 * @param random состояния игровых генераторов после завершённых действий
 * @param recruitment сроки и отложенные предложения действующих сторон
 * @param pendingPickups места подбора в порядке ожидания для каждой стороны
 * @param marches начатые переходы к объектам по действующим приказам
 * @param fronts история противостояний по наблюдениям каждой стороны
 * @param habits история открытых решений соперников по наблюдателям
 * @param strengths подтверждённые оценки силы начала раундов по наблюдателям
 * @param pendingCastle верхняя левая клетка захваченного замка до закрытия окна управления
 */
public record GameSnapshot(WorldSnapshot world, TurnState turn, Optional<Side> human, RoundMessages messages,
                           GameRandom random, Map<Side, RecruitmentState> recruitment,
                           PendingPickups pendingPickups, Optional<Cell> pendingCastle, FrontHistory fronts,
                           MarchHistory marches, HabitHistory habits, StrengthHistory strengths) {
    /**
     * Создаёт позицию без ожидающих предложений подбора.
     * @param world позиция после всех завершённых действий
     * @param turn следующее действие
     * @param human цвет человека
     * @param messages оставшиеся сообщения
     * @param random состояния генераторов
     * @param recruitment данные найма
     */
    public GameSnapshot(WorldSnapshot world, TurnState turn, Side human, RoundMessages messages,
                        GameRandom random, Map<Side, RecruitmentState> recruitment) {
        this(world, turn, Optional.of(human), messages, random, recruitment, PendingPickups.EMPTY,
                Optional.empty(), FrontHistory.EMPTY, MarchHistory.EMPTY, HabitHistory.EMPTY, StrengthHistory.EMPTY);
    }

    /**
     * Проверяет согласованность позиции, очереди и текущего этапа.
     * @throws IllegalArgumentException если продолжать раунд с этих данных нельзя
     */
    public GameSnapshot {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(turn, "turn");
        Objects.requireNonNull(human, "human");
        Objects.requireNonNull(messages, "messages");
        Objects.requireNonNull(random, "random");
        Objects.requireNonNull(pendingPickups, "pendingPickups");
        Objects.requireNonNull(pendingCastle, "pendingCastle");
        recruitment = Map.copyOf(recruitment);
        new TurnOrder(world, human).validate(turn);
        messages.validate(turn, human);
        fronts.validate(world.deployment(), turn);
        marches.validate(world, turn);
        habits.validate(turn.round(), world);
        strengths.validate(turn.round(), world.economies().keySet());
        pendingPickups.validate(turn, world.deployment().castleOwners());
        validateCastle(world, turn, human, pendingCastle);
        if (turn.phase().terminal()) {
            if (!recruitment.isEmpty() || !pendingPickups.bySide().isEmpty()) {
                throw new IllegalArgumentException("После завершения партии остались наём или подбор");
            }
        } else {
            validateRecruitment(world, turn, messages, recruitment);
        }
    }

    static GameSnapshot initial(WorldState world, Optional<Side> human, long seed) {
        var owners = world.snapshot().deployment().castleOwners();
        if (owners.size() < 2 || human.isPresent() && !owners.contains(human.orElseThrow())) {
            throw new IllegalArgumentException("Каждой из двух или более сторон нужен стартовый замок");
        }
        TurnState first = new TurnOrder(world.snapshot(), human).first(1, TurnPhase.PAYROLL);
        var dates = GameRandom.initial(seed).forRecruitment(source -> Recruitment.initial(world, source));
        return new GameSnapshot(world.snapshot(), first, human, RoundMessages.EMPTY, dates.random(), dates.value(),
                PendingPickups.EMPTY, Optional.empty(), FrontHistory.EMPTY, MarchHistory.EMPTY,
                HabitHistory.EMPTY, StrengthHistory.EMPTY);
    }

    /**
     * Проверяет, кому принадлежит управление.
     * @param side проверяемый цвет
     * @return играет ли человек за эту сторону
     */
    public boolean isHuman(Side side) {
        return human.filter(side::equals).isPresent();
    }

    TurnOrder order() {
        return new TurnOrder(world, human);
    }

    GameSnapshot after(WorldState updated, TurnState next, RoundMessages notices, GameRandom draw,
                       Map<Side, RecruitmentState> offers, PendingPickups pending) {
        var step = TurnContinuation.prepare(this, updated, next, pending);
        return new GameSnapshot(updated.snapshot(), step.turn(), human, notices, draw, offers,
                step.pickups(), step.castle(), fronts.next(this, updated, next), marches.next(this, updated, next),
                habits.retain(updated.snapshot()), strengths);
    }

    GameSnapshot withHistory(FrontHistory history, HabitHistory observed) {
        return new GameSnapshot(world, turn, human, messages, random, recruitment, pendingPickups, pendingCastle,
                history, marches, observed, strengths);
    }

    GameSnapshot withStrengths(StrengthHistory history) {
        return new GameSnapshot(world, turn, human, messages, random, recruitment, pendingPickups, pendingCastle,
                fronts, marches, habits, history);
    }

    private static void validateCastle(WorldSnapshot world, TurnState turn, Optional<Side> human,
                                       Optional<Cell> castle) {
        if (turn.phase() == TurnPhase.CASTLE_PRODUCTION && castle.isEmpty()) {
            throw new IllegalArgumentException("Не указан захваченный замок");
        }
        castle.ifPresent(cell -> validateCapture(world, turn, human.orElseThrow(() ->
                new IllegalArgumentException("Зритель не управляет захваченным замком")), cell));
    }

    private static void validateCapture(WorldSnapshot world, TurnState turn, Side human, Cell cell) {
        if (!turn.phase().allowsPendingCastle() || turn.side().orElseThrow() != human) {
            throw new IllegalArgumentException("Управление захваченным замком невозможно на этапе " + turn);
        }
        var owned = world.deployment().castlesInCaptureOrder(human);
        if (owned.size() < 2 || !owned.getLast().equals(cell)) {
            throw new IllegalArgumentException("Ожидается управление последним захваченным замком");
        }
    }

    void validateContents(WorldState restored) {
        pendingPickups.validateSites(restored, turn);
        marches.validateMap(restored);
        messages.validateContents(restored, human);
        messages.recruitment().ifPresent(plan -> plan.validate(restored,
                turn.side().orElseThrow(), turn.phase() == TurnPhase.RECRUITMENT_ARRIVALS));
        pendingCastle.flatMap(cell -> restored.castles().at(cell).order()).ifPresent(order -> {
            if (turn.phase() == TurnPhase.PICKUP || order.spentRounds() != 0) {
                throw new IllegalArgumentException("Захваченный замок не может продолжать прежний заказ");
            }
        });
    }

    private static void validateRecruitment(WorldSnapshot world, TurnState turn, RoundMessages messages,
                                            Map<Side, RecruitmentState> recruitment) {
        if (!recruitment.keySet().equals(world.deployment().castleOwners())) {
            throw new IllegalArgumentException("Набор сроков найма не соответствует действующим сторонам");
        }
        recruitment.values().forEach(state -> validateDates(state, turn.round()));
        if (messages.recruitment().isPresent()) {
            var current = recruitment.get(turn.side().orElseThrow());
            if (current.lastOfferRound().orElse(0) != turn.round()) {
                throw new IllegalArgumentException("Предложение не отмечено в истории показов");
            }
        }
    }

    private static void validateDates(RecruitmentState state, int round) {
        if (state.lastOfferRound().orElse(0) > round
                || state.pendingOffer().isPresent() && state.nextOfferRound() > round) {
            throw new IllegalArgumentException("Показ или отсрочка из будущего раунда");
        }
    }

    /** {@return единственный оставшийся владелец замков, если победитель уже определён} */
    public Optional<Side> winner() {
        var owners = world.deployment().castleOwners();
        return owners.size() == 1 ? owners.stream().findFirst() : Optional.empty();
    }

    /** {@return выбран ли режим наблюдения, включая показ итога зрителю} */
    public boolean observing() {
        return switch (turn.phase()) {
            case OBSERVATION_DECISION, VICTORY, CLOSED -> false;
            default -> human.filter(world.deployment().castleOwners()::contains).isEmpty();
        };
    }
}
