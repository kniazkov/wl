package com.kniazkov.war.core.newgame;

import com.kniazkov.war.core.side.Side;
import java.util.List;
import java.util.Objects;

/**
 * Неизменяемый выбор при нажатии «Начать». Все стороны, кроме одной, передаются компьютеру.
 * @param map параметры карты
 * @param human цвет человека
 * @param sides участники, включая человека, в результате упорядочены по очерёдности ходов
 */
public record NewGame(MapOptions map, Side human, List<Side> sides) {
    /** Проверяет состав и фиксирует собственный список без связи с окном настройки. */
    public NewGame {
        Objects.requireNonNull(map);
        Objects.requireNonNull(human);
        sides = sides.stream().sorted().toList();
        if (sides.size() < 2 || !sides.contains(human) || sides.stream().distinct().count() != sides.size()) {
            throw new IllegalArgumentException("Нужны человек и хотя бы один соперник разных цветов");
        }
    }
}
