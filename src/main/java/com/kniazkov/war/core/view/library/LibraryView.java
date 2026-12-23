package com.kniazkov.war.core.view.library;

import com.kniazkov.war.core.map.Cell;
import java.util.Optional;

/**
 * Открытый справочник для одной позиции. Ядро передаёт его только сторонам с доступом.
 * Содержимое мешков и налоги замков в справочник не входят.
 */
public interface LibraryView {
    /**
     * Находит исходную запись об охраняемых руинах.
     *
     * @param cell клетка карты
     * @return защитник и награда или пустой результат, если здесь нет охраняемых руин
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    Optional<RuinsEntry> ruins(Cell cell);

    /**
     * Находит исходную запись по любой из четырёх клеток нейтрального замка.
     *
     * @param cell клетка карты
     * @return запись о наличии или отсутствии артефакта, пустой результат вне нейтрального замка
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    Optional<CastleEntry> castle(Cell cell);
}
