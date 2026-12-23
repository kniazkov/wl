package com.kniazkov.war.session.position;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.PositionKey;
import com.kniazkov.war.engine.turn.GameState;
import java.util.EnumMap;
import java.util.Objects;
import java.util.UUID;

/**
 * Неизменяемая позиция одного сеанса вместе с готовыми ключами всех наблюдателей.
 * Идентификатор сеанса и номер версии живут только до закрытия партии.
 */
public final class SessionPosition {
    private final GameState game;
    private final UUID session;
    private final long revision;
    private final EnumMap<Side, PositionKey> keys;

    /**
     * Открывает новую или загруженную партию с новым идентификатором сеанса и версией ноль.
     * @param game начальное состояние партии
     * @throws NullPointerException если партия отсутствует
     */
    public SessionPosition(GameState game) {
        this(game, UUID.randomUUID(), 0);
    }

    private SessionPosition(GameState game, UUID session, long revision) {
        this.game = Objects.requireNonNull(game, "game");
        this.session = session;
        this.revision = revision;
        keys = new EnumMap<>(Side.class);
        for (Side side : Side.values()) {
            keys.put(side, new PositionKey(session, revision, side));
        }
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
     * {@return один и тот же ключ наблюдателя при каждом обращении к этой позиции}
     * @param observer сторона, которой предназначены сведения
     * @throws NullPointerException если сторона отсутствует
     */
    public PositionKey key(Side observer) {
        return keys.get(Objects.requireNonNull(observer, "observer"));
    }

    /**
     * Готовит следующую версию без публикации. Исходная позиция остаётся доступной читателям.
     * @param updated состояние после перехода в этой партии
     * @return следующая позиция или прежний объект, если ядро вернуло то же состояние
     * @throws ArithmeticException если номер следующей версии не помещается в long
     * @throws NullPointerException если новое состояние отсутствует
     */
    public SessionPosition next(GameState updated) {
        return updated == game ? this : new SessionPosition(updated, session, Math.incrementExact(revision));
    }
}
