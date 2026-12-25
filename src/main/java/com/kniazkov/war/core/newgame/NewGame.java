package com.kniazkov.war.core.newgame;

import com.kniazkov.war.core.side.Side;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Неизменяемый выбор перед созданием карты. Без цвета человека всеми сторонами управляет ИИ.
 * @param map параметры карты
 * @param human цвет человека, если он играет
 * @param sides участники в порядке ходов
 */
public record NewGame(MapOptions map, Optional<Side> human, List<Side> sides) {
    /**
     * Создаёт партию с участием человека.
     * @param map параметры карты
     * @param human цвет человека
     * @param sides участники
     */
    public NewGame(MapOptions map, Side human, List<Side> sides) {
        this(map, Optional.of(human), sides);
    }

    /** Проверяет состав и фиксирует собственный список без связи с окном настройки. */
    public NewGame {
        Objects.requireNonNull(map);
        Objects.requireNonNull(human);
        sides = sides.stream().sorted().toList();
        if (sides.size() < 2 || sides.stream().distinct().count() != sides.size()
                || human.isPresent() && !sides.contains(human.orElseThrow())) {
            throw new IllegalArgumentException("Нужны хотя бы две разные стороны, включая игрока, если он выбран");
        }
    }
}
