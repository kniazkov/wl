package com.kniazkov.war.core.map;

import java.util.List;
import java.util.Optional;

/**
 * Неизменяемая география одной партии, общая для всех сторон и ветвей прогноза.
 * Все запросы свойств клетки за пределами карты приводят к {@link IndexOutOfBoundsException}.
 */
public interface WorldMap {
    /**
     * Возвращает размер квадратной карты.
     *
     * @return длина стороны в клетках
     */
    int size();

    /**
     * Предоставляет общий неизменяемый индекс геометрии, если реализация карты гарантирует его точность.
     * @return индекс именно этой карты или пустой результат для общего пути
     */
    default Optional<IndexedGeometry> indexedGeometry() {
        return Optional.empty();
    }

    /**
     * Проверяет обе координаты, в том числе при поиске соседей на краю карты.
     *
     * @param cell проверяемая клетка
     * @return истина, если клетка находится на карте
     */
    boolean contains(Cell cell);

    /**
     * Возвращает исходную местность независимо от построек.
     *
     * @param cell клетка карты
     * @return исходная местность
     */
    Terrain terrain(Cell cell);

    /**
     * Проверяет наличие водного пути на клетке по географии. Мост оставляет русло открытым.
     *
     * @param cell клетка карты
     * @return истина для воды без неподвижного объекта
     */
    default boolean waterway(Cell cell) {
        return terrain(cell).water() && objectAt(cell).isEmpty();
    }

    /**
     * Проверяет, есть ли опора для пешего воина и оставленных вещей.
     * Мост и неподвижный объект дают опору независимо от исходного рельефа.
     *
     * @param cell клетка карты
     * @return истина на суше вне гор, на мосту или в неподвижном объекте
     */
    default boolean hasGround(Cell cell) {
        Terrain type = terrain(cell);
        return (!type.water() && type != Terrain.MOUNTAINS) || hasBridge(cell) || objectAt(cell).isPresent();
    }

    /**
     * Проверяет наличие дороги, включая участок на мосту.
     *
     * @param cell клетка карты
     * @return истина, если через клетку проходит дорога
     */
    boolean hasRoad(Cell cell);

    /**
     * Проверяет наличие переправы через реку.
     *
     * @param cell клетка карты
     * @return истина, если клетка занята мостом
     */
    boolean hasBridge(Cell cell);

    /**
     * Находит неподвижный объект по любой занимаемой им клетке.
     *
     * @param cell клетка карты
     * @return описание объекта или пустой результат для свободной клетки
     */
    Optional<MapObject> objectAt(Cell cell);

    /**
     * Находит объект по его постоянному идентификатору в этой партии.
     * Для поиска по любой из четырёх клеток замка служит {@link #objectAt(Cell)}.
     *
     * @param id верхняя левая клетка объекта, полученная из {@link MapObject#origin()}
     * @return объект с указанным идентификатором или пустой результат, если такого объекта нет
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    default Optional<MapObject> objectById(Cell id) {
        return objectAt(id).filter(object -> object.origin().equals(id));
    }

    /**
     * Возвращает готовый список объектов одного вида. Каждый объект встречается один раз.
     * Порядок определяется верхней левой клеткой, сверху вниз и слева направо.
     *
     * @param type вид объекта
     * @return неизменяемый список, пустой при отсутствии таких объектов
     * @throws NullPointerException если вид объекта не задан
     */
    List<MapObject> objects(MapObject.Type type);

    /**
     * Перечисляет выходы в один выбранный водоём по порядку первого кольца.
     * Учитывает воду под мостами. Наличие верфи и текущую блокаду проверяем отдельно.
     *
     * @param cell любая клетка замка
     * @return неизменяемый список, пустой при отсутствии однозначного выхода к воде
     * @throws IllegalArgumentException если на клетке нет замка
     */
    List<Cell> shipExits(Cell cell);

    /**
     * Обходит кольцо вокруг всей площади объекта от верхнего левого угла против часовой стрелки.
     * Клетки за краем карты пропускаются. Рельеф и занятость клеток на обход не влияют.
     *
     * @param object объект или предполагаемое место его размещения
     * @param distance номер кольца от границы объекта, начиная с единицы
     * @return последовательность клеток с независимым ленивым итератором для каждого обхода
     * @throws IllegalArgumentException если номер кольца меньше единицы
     * @throws IndexOutOfBoundsException если сам объект выходит за границы карты
     */
    default Iterable<Cell> ring(MapObject object, int distance) {
        return new CellRing(this, object, distance);
    }
}
