package com.kniazkov.war.session.position;

import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.MessageView;
import com.kniazkov.war.core.view.PendingDecision;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.PositionKey;
import com.kniazkov.war.core.view.TurnView;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.engine.visibility.DecisionVisibility;
import com.kniazkov.war.engine.visibility.PositionInspection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Неизменяемая позиция одного сеанса вместе с готовыми представлениями всех сторон.
 * Идентификатор сеанса и номер версии живут только до закрытия партии.
 */
public final class SessionPosition {
    private final GameState game;
    private final List<MoveEvent> events;
    private final UUID session;
    private final long revision;
    private final EnumMap<Side, PlayerPosition> players;
    private final PlayerPosition screen;

    /**
     * Открывает новую или загруженную партию с новым идентификатором сеанса и версией ноль.
     * @param game начальное состояние партии
     * @throws NullPointerException если партия отсутствует
     */
    public SessionPosition(GameState game) {
        this(game, UUID.randomUUID(), 0, List.of());
    }

    private SessionPosition(GameState game, UUID session, long revision, List<MoveEvent> events) {
        this.events = List.copyOf(events);
        this.game = Objects.requireNonNull(game, "game");
        this.session = session;
        this.revision = revision;
        var turn = game.turn();
        players = new EnumMap<>(Side.class);
        for (Side side : Side.values()) {
            var key = new PositionKey(session, revision, side);
            var inspection = new PositionInspection(game.world(), side);
            var decision = DecisionVisibility.INSTANCE.forPlayer(game, side);
            players.put(side, new PlayerPosition(key, inspection, TurnView.of(turn, key),
                    decision, game.snapshot().fronts().of(side), game.snapshot().marches().of(side),
                    game.snapshot().habits().of(side), game.snapshot().strengths().of(side)));
        }
        screen = game.snapshot().human().map(this::forPlayer).orElseGet(this::spectator);
    }

    private PlayerPosition spectator() {
        var turn = game.turn();
        var side = turn.side().orElseGet(() -> game.snapshot().world().deployment().castleOwners().stream()
                .min(Side::compareTo).orElseThrow());
        var key = new PositionKey(session, revision, side, true);
        var decision = turn.side().filter(winner -> turn.phase() == TurnPhase.OBSERVATION_END)
                .<PendingDecision>map(MessageView.Victory::new);
        return new PlayerPosition(key, forPlayer(side).inspection(), TurnView.of(turn, key),
                decision, Map.of(), Map.of(), Map.of(), Map.of());
    }

    /** {@return позиция для игрового окна, без запросов к ИИ и прав на его приказы} */
    public PlayerPosition screen() {
        return screen;
    }

    /** {@return полное состояние партии для ядра и владельца сеанса} */
    public GameState game() {
        return game;
    }

    /** {@return идентификатор, общий для всех версий с момента открытия партии} */
    public UUID session() {
        return session;
    }

    /** {@return номер версии позиции в этом сеансе} */
    public long revision() {
        return revision;
    }

    /**
     * Выдаёт готовую позицию для человека или ИИ. До смены версии объект для каждой стороны один.
     * @param observer сторона, которой предназначены сведения
     * @return ключ и осмотр этой позиции от лица наблюдателя
     * @throws NullPointerException если сторона отсутствует
     */
    public PlayerPosition forPlayer(Side observer) {
        return players.get(Objects.requireNonNull(observer, "observer"));
    }

    /**
     * {@return ключ из представления, выданного наблюдателю}
     * @param observer сторона, которой предназначены сведения
     * @throws NullPointerException если сторона отсутствует
     * @see #forPlayer(Side)
     */
    public PositionKey key(Side observer) {
        return forPlayer(observer).key();
    }

    /**
     * Готовит следующую версию без публикации. Исходная позиция остаётся доступной читателям.
     * @param updated состояние после перехода в этой партии
     * @return следующая позиция или прежний объект, если ядро вернуло то же состояние
     * @throws ArithmeticException если номер следующей версии не помещается в long
     * @throws NullPointerException если новое состояние отсутствует
     */
    public SessionPosition next(GameState updated) {
        return next(updated, List.of());
    }

    /**
     * Прикрепляет к новой версии события только последней команды.
     * @param updated результат исполнения
     * @param moves события для карты без влияния на автосохранение
     * @return версия, которую ещё предстоит записать
     */
    public SessionPosition next(GameState updated, List<MoveEvent> moves) {
        return updated == game ? this : new SessionPosition(updated, session, Math.incrementExact(revision), moves);
    }

    /** {@return события перехода, при открытии сохранения список всегда пуст} */
    public List<MoveEvent> events() {
        return events;
    }
}
