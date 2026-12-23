package com.kniazkov.war.core.side;

/** Общая отметка нейтральных владений вне очереди ходов. */
enum Neutral implements Owner {
    /** Единственный экземпляр, доступный через {@link Owner#NEUTRAL}. */
    INSTANCE
}
