package com.kniazkov.war.ai.projection;

import com.kniazkov.war.ai.strength.SideStrength;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.strength.SideScore;
import java.util.Optional;

/**
 * Условная оценка S отвечающего цвета, не сведения о его скрытой действительной позиции.
 * @param actor отвечающий цвет
 * @param round раунд рассматриваемой расстановки
 * @param score составляющие S с общими весами P12
 * @param army P08 с исходными ссылками, пусто только у выбывшего цвета
 */
public record PresumedStrength(Side actor, int round, SideScore score, Optional<SideStrength> army) {
}
