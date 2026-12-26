package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.library.LibraryView;
import java.util.List;
import java.util.Optional;

/** Осмотр карты от лица одной стороны в одной позиции. Для человека и ИИ действуют одинаковые ограничения. */
public interface Inspection {
    /** {@return сторона, чьи права на просмотр действуют для всех запросов} */
    Side observer();

    /** {@return запас золота у самой стороны наблюдателя} */
    long gold();

    /** {@return общедоступная география с индексами замков, руин, храмов и библиотек} */
    WorldMap map();

    /**
     * Находит владельца замка даже без гарнизона или владельца стека вне замка.
     * @param cell клетка поля или любая из четырёх клеток замка
     * @return владелец, включая {@link Owner#NEUTRAL} для нейтрального замка, или пустой результат в пустом поле
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    Optional<Owner> ownerAt(Cell cell);

    /**
     * Перечисляет все стеки на карте, включая нейтральные гарнизоны. Пустые замки пропускает.
     * Отдельные приказы участников одного стека не создают дополнительных отметок.
     * @return общий неизменяемый список по строкам сверху вниз, внутри строки слева направо
     * @see #ownStackCells()
     * @see #enemyStackCells()
     */
    List<StackMarker> stackMarkers();

    /**
     * Находит стартовый замок наблюдателя по длительности непрерывного владения.
     * При повторном захвате срок владения отсчитывается заново.
     * @return верхняя левая клетка замка или пустой результат, если у наблюдателя нет замков
     * @see #ownCastleCells()
     * @see #ownCastle(Cell)
     */
    Optional<Cell> startingCastle();

    /**
     * Перечисляет все замки наблюдателя, включая замки без гарнизона.
     * Каждый замок представлен одной верхней левой клеткой независимо от времени захвата.
     * @return неизменяемый список клеток по строкам сверху вниз, внутри строки слева направо
     * @see #startingCastle()
     * @see #ownCastle(Cell)
     * @see #ownStackCells()
     */
    List<Cell> ownCastleCells();

    /**
     * Показывает свой замок и ход производства независимо от того, чья сейчас очередь.
     * @param cell любая из четырёх клеток замка
     * @return сведения владельца или пустой результат, если на клетке нет своего замка
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @see #ownCastleCells()
     * @see #ownStack(Cell)
     * @see #castle(Cell)
     */
    Optional<OwnCastleView> ownCastle(Cell cell);

    /**
     * Перечисляет все свои стеки, включая отряды без приказов и непустые гарнизоны.
     * Каждое место встречается один раз. Для замка указана его верхняя левая клетка.
     * @return неизменяемый список клеток по строкам сверху вниз, внутри строки слева направо
     * @see #ownCastleCells()
     * @see #enemyStackCells()
     * @see #ownStack(Cell)
     */
    List<Cell> ownStackCells();

    /**
     * Показывает своих воинов со всеми характеристиками и действующими приказами.
     * @param cell клетка поля или любая из четырёх клеток замка
     * @return свой стек или пустой результат, если на месте нет своих воинов
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @see #ownStackCells()
     * @see #ownUnit(UnitId)
     * @see #stack(Cell)
     * @see #ownOrders()
     */
    Optional<OwnStackView> ownStack(Cell cell);

    /**
     * Находит своего воина на карте по постоянному номеру в пределах партии.
     * Воин без задания доступен с пустым приказом.
     * @param id номер воина
     * @return сведения о воине или пустой результат, если у наблюдателя нет такого воина на карте
     * @throws NullPointerException если номер не задан
     * @see #ownStack(Cell)
     * @see #ownOrders()
     */
    Optional<OwnUnitView> ownUnit(UnitId id);

    /**
     * Показывает каждый действующий приказ своей стороны один раз вместе с текущей клеткой отряда.
     * Выделение воинов и приоритеты посадки и высадки на порядок списка не влияют.
     * @return неизменяемый список в порядке назначения, пустой при отсутствии заданий
     * @see #ownStack(Cell)
     * @see #ownUnit(UnitId)
     */
    List<OrderView> ownOrders();

    /**
     * Перечисляет клетки всех вражеских стеков вне замков.
     * Каждый стек встречается один раз независимо от числа отрядов на клетке.
     * @return неизменяемый список по строкам сверху вниз, внутри строки слева направо
     * @see #stack(Cell)
     * @see #castle(Cell)
     * @see #ownStackCells()
     */
    List<Cell> enemyStackCells();

    /**
     * Показывает весь вражеский стек на клетке вне замка независимо от заданий его участников.
     * @param cell клетка карты
     * @return состав стека, пустой результат на свободной клетке, в своём стеке или в любом замке
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @see #enemyStackCells()
     * @see #ownStack(Cell)
     * @see #castle(Cell)
     */
    Optional<StackInspectionView> stack(Cell cell);

    /**
     * Показывает вражеский или нейтральный замок по любой из четырёх его клеток.
     * @param cell клетка карты
     * @return доступные сведения, пустой результат в своём замке или вне замка
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @see #ownCastle(Cell)
     */
    Optional<CastleInspectionView> castle(Cell cell);

    /**
     * Перечисляет места всех непустых мешков, в том числе в охраняемых руинах.
     * Мешок в замке представлен одной верхней левой клеткой.
     * @return общий неизменяемый список клеток по строкам сверху вниз, внутри строки слева направо
     * @see #bag(Cell)
     */
    List<Cell> bagCells();

    /**
     * Различает отсутствие мешка, видимый значок и доступное содержимое.
     * @param cell клетка поля или любая из четырёх клеток замка
     * @return сведения о мешке для этой стороны без подбора и изменения позиции
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @see #bagCells()
     */
    BagInspectionView bag(Cell cell);

    /**
     * {@return справочник наблюдателя или пустой результат, пока его рыцари не посетили библиотеку}
     * @see #castle(Cell)
     * @see #ruins(Cell)
     */
    Optional<LibraryView> library();

    /** {@return подтверждённый доступ к справочнику, независимо от доступности его содержания в модели} */
    default boolean libraryAccess() {
        return library().isPresent();
    }

    /**
     * Перечисляет ещё не взятые руины независимо от доступа к справочнику.
     * @return общий неизменяемый список клеток по строкам сверху вниз, внутри строки слева направо
     * @see #ruins(Cell)
     */
    List<Cell> guardedRuinsCells();

    /**
     * Показывает состояние руин с учётом доступа стороны к справочнику.
     * @param cell клетка карты
     * @return доступные сведения о руинах или пустой результат, если на клетке нет руин
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @see #guardedRuinsCells()
     * @see #library()
     * @see #bag(Cell)
     */
    Optional<RuinsInspectionView> ruins(Cell cell);
}
