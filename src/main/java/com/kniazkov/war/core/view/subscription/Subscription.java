package com.kniazkov.war.core.view.subscription;

/** Независимая подписка одного получателя на позиции своей стороны. */
@FunctionalInterface
public interface Subscription extends AutoCloseable {
    /**
     * Прекращает доставку и отбрасывает ожидающие позиции. Начатый вызов может завершиться.
     * Повторное закрытие безопасно. Исполнителем по-прежнему распоряжается подписчик.
     */
    @Override
    void close();
}
