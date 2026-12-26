package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.view.strength.SideScore;
import java.util.OptionalDouble;

/**
 * Две составляющие сравнения одной пары в один момент.
 * @param round сравниваемый раунд
 * @param own сила наблюдателя
 * @param opponent сила того же соперника
 */
public record Comparison(int round, SideScore own, SideScore opponent) {
    /** {@return отношение сил или отсутствие конечного отношения при нулевом знаменателе} */
    public OptionalDouble ratio() {
        return opponent.total() == 0 ? OptionalDouble.empty() : OptionalDouble.of(own.total() / opponent.total());
    }

    /** {@return определено ли направление сравнения (не обе стороны нулевые)} */
    public boolean meaningful() {
        return own.total() != 0 || opponent.total() != 0;
    }
}
