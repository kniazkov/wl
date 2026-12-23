package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.ProductionNotice;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.random.GameRandom;
import com.kniazkov.war.engine.recruitment.RecruitmentState;
import com.kniazkov.war.engine.state.WorldState;
import java.util.List;
import java.util.Map;

/**
 * Неизменяемая партия во время раунда. Действие возвращает новую позицию вместе с местом продолжения.
 * Вызов вне своего этапа или за другой цвет отклоняется до изменений и обращения к генератору.
 */
public final class GameState {
    private final WorldState world;
    private final GameSnapshot snapshot;

    private GameState(WorldState world, GameSnapshot snapshot) {
        this.world = world;
        this.snapshot = snapshot;
    }

    /**
     * Открывает первый раунд с уже размещёнными гарнизонами, без выпуска войск.
     * @param world начальная позиция
     * @param human цвет игрока
     * @param seed начальное значение для игровых генераторов новой партии
     * @return партия перед первым начислением налогов
     * @throws IllegalArgumentException если у человека нет замка или отсутствует соперник
     */
    public static GameState start(WorldState world, Side human, long seed) {
        if (!world.snapshot().deployment().castleOwners().contains(human)) {
            throw new IllegalArgumentException("У человека нет стартового замка");
        }
        TurnState first = new TurnOrder(world.snapshot(), human).first(1, TurnPhase.PAYROLL);
        var dates = GameRandom.initial(seed).forRecruitment(source -> Recruitment.initial(world, source));
        var initial = new GameSnapshot(world.snapshot(), first, human, RoundMessages.EMPTY,
                dates.random(), dates.value());
        return new GameState(world, initial);
    }

    /**
     * Восстанавливает позицию без исполнения действий.
     * @param map география этой партии
     * @param snapshot последняя подтверждённая точка продолжения
     * @return партия на указанном в снимке этапе
     * @throws IllegalStateException если партия окончательно закрыта
     */
    public static GameState restore(WorldMap map, GameSnapshot snapshot) {
        if (snapshot.turn().phase() == TurnPhase.CLOSED) {
            throw new IllegalStateException("Закрытую партию нельзя возобновить");
        }
        WorldState restored = WorldState.restore(map, snapshot.world());
        snapshot.pendingPickups().validateSites(restored, snapshot.turn());
        snapshot.messages().validateContents(restored, snapshot.human());
        snapshot.messages().recruitment().ifPresent(plan -> plan.validate(restored,
                snapshot.turn().side().orElseThrow(), snapshot.turn().phase() == TurnPhase.RECRUITMENT_ARRIVALS));
        return new GameState(restored, snapshot);
    }

    /** {@return полная позиция ядра после уже исполненных действий} */
    public WorldState world() {
        return world;
    }

    /** {@return согласованные данные для записи и продолжения партии} */
    public GameSnapshot snapshot() {
        return snapshot;
    }

    /** {@return раунд, этап и обрабатываемая сторона} */
    public TurnState turn() {
        return snapshot.turn();
    }

    /**
     * Завершает заказы всех сторон и готовит сообщения начала следующего раунда.
     * @return партия перед первым сообщением или выплатой жалования
     */
    public GameState finishProduction() {
        require(TurnPhase.PRODUCTION);
        int round = Math.incrementExact(turn().round());
        var result = world.castles().finishProduction(turn().round());
        var messages = RoundMessages.afterProduction(result.state(), round, snapshot.human(), result.releases());
        return beforePayroll(result.state(), round, messages);
    }

    /**
     * Закрывает ровно одно сообщение замка.
     * @param expected показанное сообщение
     * @return партия с оставшейся очередью или перед первой выплатой
     */
    public GameState closeProductionNotice(ProductionNotice expected) {
        require(TurnPhase.PRODUCTION_NOTICE);
        return beforePayroll(world, turn().round(), snapshot.messages().withoutFirst(expected));
    }

    private GameState beforePayroll(WorldState updated, int round, RoundMessages messages) {
        TurnState next = messages.production().isEmpty()
                ? new TurnOrder(updated.snapshot(), snapshot.human()).first(round, TurnPhase.PAYROLL)
                : TurnState.forSide(round, TurnPhase.PRODUCTION_NOTICE, snapshot.human());
        return transition(updated, next, messages);
    }

    /**
     * Один раз начисляет налоги и выплачивает жалование очередной стороне.
     * Сохраняет состояние выбора дезертиров вместе с потерями и следующим этапом.
     * @param side ожидаемый цвет
     * @return партия после расчёта, включая ещё не показанные потери человека
     */
    public GameState settle(Side side) {
        require(TurnPhase.PAYROLL, side);
        var payment = snapshot.random().forDesertion(source -> world.economy().settle(side, source));
        var result = payment.value();
        var messages = side == snapshot.human()
                ? new RoundMessages(List.of(), result.losses()) : snapshot.messages();
        TurnState next = order().next(turn(), TurnPhase.MOVEMENT);
        if (next.phase() == TurnPhase.MOVEMENT && !messages.losses().isEmpty()) {
            next = TurnState.forSide(turn().round(), TurnPhase.DESERTION_NOTICE, snapshot.human());
        }
        return transition(result.state(), next, messages, payment.random());
    }

    /**
     * Закрывает сводку без повторной выплаты.
     * @return партия перед восстановлением очков
     */
    public GameState closeDesertionNotice() {
        require(TurnPhase.DESERTION_NOTICE);
        return transition(world, TurnState.global(turn().round(), TurnPhase.MOVEMENT), RoundMessages.EMPTY);
    }

    /**
     * Восстанавливает очки уцелевших воинов всех сторон.
     * @return позиция для первой оценки ИИ
     */
    public GameState refreshMovement() {
        require(TurnPhase.MOVEMENT);
        TurnState next = order().first(turn().round(), TurnPhase.ASSESSMENT);
        return transition(MovementReset.apply(world), next, RoundMessages.EMPTY);
    }

    /**
     * Продвигает очередь после подготовки оценки сторон внешним анализатором.
     * @param side компьютерная сторона
     * @return партия перед следующей оценкой, наймом или первым ходом
     */
    public GameState finishAssessment(Side side) {
        require(TurnPhase.ASSESSMENT, side);
        TurnPhase following = turn().round() < TurnState.FIRST_RECRUITMENT_ROUND
                ? TurnPhase.ORDERS : TurnPhase.RECRUITMENT;
        return advance(following);
    }

    /**
     * Открывает операции найма для данной позиции.
     * @return проверка срока, решение стороны и закрытие сообщения о прибытии
     */
    public Recruitment recruitment() {
        return new Recruitment(this);
    }

    /** {@return постановка мест в очередь и решения о подборе бонусов} */
    public Pickups pickups() {
        return new Pickups(this);
    }

    /** {@return операции выбытия, выбора наблюдения и завершения партии} */
    public Elimination elimination() {
        return new Elimination(this);
    }

    /**
     * Назначает производство во время хода владельца.
     * @param side действующая сторона
     * @param castle клетка своего замка
     * @param type доступный в нём тип войск
     * @return новая позиция на том же этапе хода
     */
    public GameState orderProduction(Side side, Cell castle, UnitType type) {
        require(TurnPhase.ORDERS, side);
        return transition(world.castles().order(side, castle, type), turn(), RoundMessages.EMPTY);
    }

    /**
     * Передаёт ход следующему цвету или завершает очередь ходов.
     * @param side сторона, закончившая ход
     * @return партия перед следующим ходом или общим выпуском
     */
    public GameState endTurn(Side side) {
        require(TurnPhase.ORDERS, side);
        return advance(TurnPhase.PRODUCTION);
    }

    private GameState advance(TurnPhase following) {
        return transition(world, order().next(turn(), following), RoundMessages.EMPTY);
    }

    private TurnOrder order() {
        return new TurnOrder(world.snapshot(), snapshot.human());
    }

    private GameState transition(WorldState updated, TurnState next, RoundMessages messages) {
        return transition(updated, next, messages, snapshot.random());
    }

    private GameState transition(WorldState updated, TurnState next, RoundMessages messages, GameRandom random) {
        return transition(updated, next, messages, random, snapshot.recruitment());
    }

    GameState transition(WorldState updated, TurnState next, RoundMessages messages, GameRandom random,
                         Map<Side, RecruitmentState> recruitment) {
        return transition(updated, next, messages, random, recruitment, snapshot.pendingPickups());
    }

    GameState transition(WorldState updated, TurnState next, RoundMessages messages, GameRandom random,
                         Map<Side, RecruitmentState> recruitment, PendingPickups pending) {
        if (next.phase() == TurnPhase.ORDERS) {
            Side side = next.side().orElseThrow();
            pending = pending.beforeOrders(updated, side);
            if (!pending.queue(side).isEmpty()) {
                next = TurnState.forSide(next.round(), TurnPhase.PICKUP, side);
            }
        }
        var saved = new GameSnapshot(updated.snapshot(), next, snapshot.human(), messages,
                random, recruitment, pending);
        return new GameState(updated, saved);
    }

    void require(TurnPhase phase, Side side) {
        require(phase);
        if (turn().side().orElseThrow() != side) {
            throw new IllegalStateException("Действие другой стороны на этапе " + turn());
        }
    }

    void require(TurnPhase phase) {
        if (turn().phase() != phase) {
            throw new IllegalStateException("Сейчас ожидается " + turn() + ", запрошено " + phase);
        }
    }
}
