package com.kniazkov.war.core.view;

import com.kniazkov.war.core.side.Side;
import java.util.Objects;
import java.util.UUID;

/**
 * Определяет, для какой позиции и от лица какой стороны подготовлены сведения.
 * При повторном открытии той же партии меняется идентификатор сеанса.
 *
 * @param session идентификатор текущего запуска партии
 * @param revision версия позиции, меняется в том числе при смене этапа или активной стороны
 * @param observer сторона, от лица которой видна карта
 * @param spectator ключ зрителя в партии без человека, не даёт прав выбранной стороны
 */
public record PositionKey(UUID session, long revision, Side observer, boolean spectator) {
    /**
     * Ключ участника партии.
     * @param session идентификатор сеанса
     * @param revision версия позиции
     * @param observer цвет игрока
     */
    public PositionKey(UUID session, long revision, Side observer) {
        this(session, revision, observer, false);
    }

    /**
     * Проверяет обязательные части ключа.
     *
     * @throws IllegalArgumentException если версия отрицательна
     * @throws NullPointerException если отсутствует сеанс или наблюдатель
     */
    public PositionKey {
        Objects.requireNonNull(session, "session");
        Objects.requireNonNull(observer, "observer");
        if (revision < 0) {
            throw new IllegalArgumentException("revision < 0");
        }
    }
}
