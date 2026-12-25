package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.generation.content.ContentResult;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/** Решение до создания партии и первой записи на диск. */
public sealed interface BalanceResult {
    /** {@return число завершённых попыток, в том числе отклонённых} */
    int attempts();

    /**
     * Победитель первой успешной серии. Порядок цветов и отчётов совпадает с порядком стартов.
     * @param attempts сколько попыток проверено до конца серии
     * @param number номер выбранной попытки от единицы
     * @param content все варианты выбранной карты
     * @param variant индекс выбранного варианта от нуля
     * @param colors назначенные цвета
     * @param report сроки и результаты проверки
     */
    record Selected(int attempts, int number, ContentResult.Ready content, int variant,
                    List<Side> colors, Report report) implements BalanceResult {
        /** Фиксирует назначение до передачи в приложение. */
        public Selected {
            colors = List.copyOf(colors);
        }
    }

    /**
     * Сроки в раундах от единицы. Отсутствие подходящей атаки не означает нулевой срок.
     * @param any первый возможный штурм
     * @param likely первая атака с вероятностью захвата не ниже половины
     */
    record Timing(OptionalInt any, OptionalInt likely) {
        static Timing of(int any, int likely) {
            return new Timing(round(any), round(likely));
        }
    }

    /**
     * Подготовка захвата нейтрального замка с верфью или производством летающих воинов.
     * @param castle цель серии
     * @param type тип подготовленных воинов
     * @param routes маршруты волн от своего замка до разных позиций у стен
     * @param waitRounds раунды накопления до начала подготовки
     * @param attackRound общий раунд атаки
     * @param chance вероятность захвата за всю серию
     */
    record Siege(Cell castle, UnitType type, List<List<Cell>> routes, long waitRounds,
                 long attackRound, BigDecimal chance) {
        /** Каждая волна состоит из восьми новых воинов указанного типа. */
        public Siege {
            routes = routes.stream().map(List::copyOf).toList();
        }
    }

    /**
     * Индивидуальные сроки и источники транспорта.
     * @param origin верхняя левая клетка старта
     * @param targets сроки по каждому нейтральному замку
     * @param first лучшие сроки по всем целям
     * @param priority самый ранний выгодный штурм до любого соперника
     * @param exits проверенные серии атак для получения транспорта
     */
    record Start(Cell origin, Map<Cell, Timing> targets, Timing first, OptionalInt priority, List<Siege> exits) {
        /** Закрепляет сроки и варианты выхода. */
        public Start {
            targets = Map.copyOf(targets);
            exits = List.copyOf(exits);
        }
    }

    /**
     * Общие показатели расстановки.
     * @param starts результаты по сторонам
     * @param targets наибольшее число разных целей
     * @param byDeadline число разных целей к самому раннему удачному сроку плюс один
     * @param round первый раунд достижения максимума пар
     * @param approach самый ранний подход к сопернику
     * @param blocked число подходов к особым местам, перекрытых руинами
     */
    record Report(List<Start> starts, int targets, int byDeadline, OptionalInt round,
                  OptionalInt approach, int blocked) {
        /** Сохраняет порядок стартовых позиций. */
        public Report {
            starts = List.copyOf(starts);
        }
    }

    /**
     * Все серии исчерпаны. При равенстве частот указывается первый по номеру отказ.
     * @param attempts число проверенных попыток
     * @param game настройки для возврата в окно новой партии
     * @param reason самый частый отказ
     * @param frequency число попыток с этим отказом
     */
    record Failed(int attempts, NewGame game, Failure reason, int frequency) implements BalanceResult {
    }

    /**
     * Пользователь отменил генерацию до создания партии.
     * @param attempts число уже учтённых попыток
     * @param game прежние настройки
     */
    record Cancelled(int attempts, NewGame game) implements BalanceResult {
    }

    /** Причина отбраковки целой попытки. */
    enum Failure {
        /** Береговая линия, болота или реки. */
        COASTLINE,
        /** Число или размеры островов. */
        LANDMASSES,
        /** Площадки на островах. */
        ISLAND_SITES,
        /** Хребты и предгорья. */
        HIGHLANDS,
        /** Расстановка замков. */
        CASTLES,
        /** Расстановка руин. */
        RUINS,
        /** Переправы с малых островов. */
        ISLAND,
        /** Списки производства. */
        PRODUCTION,
        /** Соперник доступен раньше третьего раунда. */
        DISTANCE,
        /** Рыцарь может обследовать руины в первом раунде. */
        EARLY_RUINS,
        /** Не подтверждён выход с острова или из долины. */
        EXIT,
        /** Исходный гарнизон не может получить доступ ко всем замкам. */
        UNREACHABLE,
        /** Односторонняя перевозка войск. */
        ONE_WAY
    }

    private static OptionalInt round(int value) {
        return value == Board.NEVER ? OptionalInt.empty() : OptionalInt.of(value);
    }
}
