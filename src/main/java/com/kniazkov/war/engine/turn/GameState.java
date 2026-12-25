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
import java.util.Optional;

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
        return new GameState(world, new GameSnapshot(world.snapshot(), first, human, RoundMessages.EMPTY,
                dates.random(), dates.value()));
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
        snapshot.validateContents(restored);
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

    /** {@return партия после выпуска войск, перед уведомлениями и выплатой жалования} */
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
        return transition(result.state(), next, messages, payment.random(), snapshot.recruitment());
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

    /** {@return проверка срока найма, решение стороны и закрытие сообщения о прибытии} */
    public Recruitment recruitment() {
        return new Recruitment(this);
    }

    /** {@return постановка мест в очередь и решения о подборе бонусов} */
    public Pickups pickups() {
        return new Pickups(this);
    }

    /** {@return управление захваченным человеком замком} */
    public CastleProduction castleProduction() {
        return new CastleProduction(this);
    }

    /**
     * {@return управление своим замком во время отдачи приказов без открытия обязательного окна}
     * @param cell клетка выбранного замка
     */
    public CastleProduction castleProduction(Cell cell) {
        return new CastleProduction(this, cell);
    }

    /** {@return подготовка, проверка и подтверждение смены заказа} */
    public ProductionChanges production() {
        return new ProductionChanges(this);
    }

    /** {@return операции выбытия, выбора наблюдения и завершения партии} */
    public Elimination elimination() {
        return new Elimination(this);
    }

    /**
     * {@return позиция после выбора производства без подтверждения}
     * @param side действующая сторона
     * @param castle клетка своего замка
     * @param type доступный в нём тип войск
     * @throws IllegalStateException если сейчас нельзя отдать приказ или нужно подтвердить потерю прогресса
     */
    public GameState orderProduction(Side side, Cell castle, UnitType type) {
        var changes = production();
        return changes.apply(changes.plan(side, castle, Optional.of(type)));
    }

    /**
     * {@return партия перед ходом следующей стороны или общим выпуском войск}
     * @param side сторона, закончившая ход
     */
    public GameState endTurn(Side side) {
        require(TurnPhase.ORDERS, side);
        return advance(TurnPhase.PRODUCTION);
    }

    private GameState advance(TurnPhase following) {
        return transition(world, order().next(turn(), following), RoundMessages.EMPTY);
    }

    GameState withFronts(FrontHistory fronts) {
        return new GameState(world, snapshot.withFronts(fronts));
    }

    private TurnOrder order() {
        return new TurnOrder(world.snapshot(), snapshot.human());
    }

    GameState transition(WorldState updated, TurnState next, RoundMessages messages) {
        return transition(updated, next, messages, snapshot.random(), snapshot.recruitment());
    }

    GameState transition(WorldState updated, TurnState next, RoundMessages messages, GameRandom random,
                         Map<Side, RecruitmentState> recruitment) {
        return transition(updated, next, messages, random, recruitment, snapshot.pendingPickups());
    }

    GameState transition(WorldState updated, TurnState next, RoundMessages messages, GameRandom random,
                         Map<Side, RecruitmentState> recruitment, PendingPickups pending) {
        var step = TurnContinuation.prepare(snapshot, updated, next, pending);
        var saved = new GameSnapshot(updated.snapshot(), step.turn(), snapshot.human(), messages,
                random, recruitment, step.pickups(), step.castle(), snapshot.fronts().next(snapshot, updated, next));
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
