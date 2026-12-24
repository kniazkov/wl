package com.kniazkov.war.session.save;

import java.io.IOException;
import java.util.List;

/** Доступ сеанса к целым записям. Постоянные номера партий начинаются с единицы. */
public interface GameFiles {
    /**
     * Перечисляет опубликованные файлы, в том числе повреждённые или неизвестной версии.
     * @return неизменяемый список занятых номеров по возрастанию
     * @throws IOException если каталог недоступен
     */
    List<Long> numbers() throws IOException;

    /**
     * Читает запись целиком, ограничивая объём до выделения памяти.
     * @param number номер партии
     * @param limit наибольшая длина записи в байтах
     * @return независимая копия данных
     * @throws IOException если чтение невозможно или размер превышает ограничение
     */
    byte[] read(long number, int limit) throws IOException;

    /**
     * Заменяет прежнюю запись только после успешной записи всех данных.
     * @param number номер партии
     * @param data полный набор байтов, неизменный до возврата из вызова
     * @throws IOException если запись или атомарная замена невозможна
     */
    void write(long number, byte[] data) throws IOException;
}
