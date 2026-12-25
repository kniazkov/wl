package com.kniazkov.war.core.view.subscription;

import com.kniazkov.war.core.view.PlayerPosition;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** Источник подтверждённых позиций для игрового окна или одной стороны. */
@FunctionalInterface
public interface PositionSource {
    /**
     * Сразу ставит на доставку текущую позицию, затем каждую новую версию в порядке публикации.
     * В пределах одной подписки вызовы обработчика не пересекаются даже при работе с пулом потоков.
     * Отказ исполнителя или исключение обработчика прекращает эту подписку.
     * @param executor исполнитель обработчика, например диспетчер потока интерфейса
     * @param subscriber получатель позиций
     * @return подписка, которую владелец закрывает вместе с панелью или анализатором
     * @throws IllegalStateException если сеанс закрыт
     * @throws NullPointerException если отсутствует исполнитель или получатель
     */
    Subscription subscribe(Executor executor, Consumer<? super PlayerPosition> subscriber);
}
