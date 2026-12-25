package com.kniazkov.war.session.save;

import java.io.IOException;
import java.util.List;

/** Доступ сеанса к парам файлов. Постоянные номера партий начинаются с единицы. */
public interface GameFiles {
    /**
     * Перечисляет опубликованные позиции, в том числе повреждённые или неизвестной версии.
     * @return неизменяемый список занятых номеров по возрастанию
     * @throws IOException если каталог недоступен
     */
    List<Long> numbers() throws IOException;

    /**
     * Подбирает свободный номер. Его занимает только успешное создание файлов.
     * @return номер, для которого ещё нет ни карты, ни позиции
     * @throws IOException если каталог недоступен или все номера заняты
     */
    long nextNumber() throws IOException;

    /**
     * Читает неизменяемую карту с исходными данными замков и руин.
     * @param number номер партии
     * @param limit наибольшая длина файла в байтах
     * @return независимая копия данных
     * @throws IOException если чтение невозможно или размер превышает ограничение
     */
    byte[] readMap(long number, int limit) throws IOException;

    /**
     * Читает последнюю опубликованную позицию.
     * @param number номер партии
     * @param limit наибольшая длина файла в байтах
     * @return независимая копия данных
     * @throws IOException если чтение невозможно или размер превышает ограничение
     */
    byte[] readPosition(long number, int limit) throws IOException;

    /**
     * Записывает карту до публикации первой позиции. Перезапись занятого номера запрещена.
     * @param number свободный номер партии
     * @param map полные данные карты
     * @param position первая позиция на этой карте
     * @throws IOException если номер занят или запись невозможна
     */
    void create(long number, byte[] map, byte[] position) throws IOException;

    /**
     * Атомарно заменяет только позицию существующей партии.
     * @param number номер партии
     * @param position новое состояние
     * @throws IOException если запись или атомарная замена невозможна
     */
    void update(long number, byte[] position) throws IOException;

    /**
     * Удаляет опубликованную позицию и её карту, если карта ещё существует.
     * @param number номер выбранной партии
     * @throws IOException если позиция отсутствует или удаление невозможно
     */
    void delete(long number) throws IOException;
}
